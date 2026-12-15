[CmdletBinding()]
param(
    [ValidateRange(1, 2)] [int] $Runs = 2,
    [string] $Maven = (Join-Path $PSScriptRoot $(if ([IO.Path]::DirectorySeparatorChar -eq '\') { '../mvnw.cmd' } else { '../mvnw' })),
    [string] $IntegrationTestFilter = '',
    [string] $UnitTestFilter = '',
    [ValidateSet('', 'mysql-tests', 'backend-e2e')] [string] $TestProfile = ''
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function New-Secret {
    $bytes = New-Object 'byte[]' 32
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) }
    finally { $generator.Dispose() }
    $alphabet = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789'
    return -join ($bytes | ForEach-Object { $alphabet[[int]$_ % $alphabet.Length] })
}
function Invoke-Docker {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]] $DockerArgs)
    & docker @DockerArgs
    if ($LASTEXITCODE -ne 0) { throw "Docker command failed (exit $LASTEXITCODE): docker $($DockerArgs[0])" }
}
function Get-TestReportTotals {
    param([string] $ReportRoot)
    $totals = [ordered]@{ tests = 0; failures = 0; errors = 0; skipped = 0; reportFiles = 0 }
    foreach ($kind in @('surefire-reports', 'failsafe-reports')) {
        $source = Join-Path $ReportRoot $kind
        if (-not (Test-Path $source)) { continue }
        foreach ($file in (Get-ChildItem $source -Filter 'TEST-*.xml' -File -ErrorAction SilentlyContinue)) {
            $xml = [xml](Get-Content $file.FullName -Raw)
            foreach ($suite in $xml.SelectNodes('//testsuite')) {
                $totals.tests += [int]$suite.tests
                $totals.failures += [int]$suite.failures
                $totals.errors += [int]$suite.errors
                $totals.skipped += [int]$suite.skipped
            }
            $totals.reportFiles++
        }
    }
    return [PSCustomObject]$totals
}

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Docker CLI is required.' }
if ($IntegrationTestFilter -and $IntegrationTestFilter -notmatch '^[A-Za-z0-9_.,*]+$') { throw 'IntegrationTestFilter contains unsupported characters.' }
if ($UnitTestFilter -and $UnitTestFilter -notmatch '^[A-Za-z0-9_.,*]+$') { throw 'UnitTestFilter contains unsupported characters.' }
$guardedEnvironmentNames = @('DB_TEST_URL', 'DB_TEST_USERNAME', 'DB_TEST_PASSWORD', 'DB_TEST_DATABASE', 'DESTINATION_BACKFILL_TEST_URL', 'DESTINATION_BACKFILL_TEST_USERNAME', 'DESTINATION_BACKFILL_TEST_PASSWORD', 'DESTINATION_BACKFILL_TEST_DATABASE', 'TP_TEST_RUN_ID', 'TP_TEST_MYSQL_HOSTNAME', 'JPA_DISPOSABLE_REHEARSAL', 'JPA_DISPOSABLE_JDBC_URL', 'JPA_DISPOSABLE_USERNAME', 'JPA_DISPOSABLE_PASSWORD', 'JPA_DISPOSABLE_CONTAINER_ID', 'SPRING_DATASOURCE_URL', 'SPRING_DATASOURCE_USERNAME', 'SPRING_DATASOURCE_PASSWORD')
$preconfiguredDatabaseEnvironment = @($guardedEnvironmentNames | Where-Object { [Environment]::GetEnvironmentVariable($_) })
if ($preconfiguredDatabaseEnvironment.Count -gt 0) { throw 'Refusing to run with inherited datasource credentials or target overrides; values were not displayed or used.' }
foreach ($name in @('MAVEN_OPTS', 'JAVA_TOOL_OPTIONS')) {
    $value = [Environment]::GetEnvironmentVariable($name)
    if ($value -and $value -match '(?i)spring\.datasource|DB_TEST_|JPA_DISPOSABLE_|DESTINATION_BACKFILL_TEST_') {
        throw "Refusing to run with a database target override embedded in $name; value was not displayed or used."
    }
}
$dockerServerVersion = (& docker info --format '{{.ServerVersion}}').Trim()
if ($LASTEXITCODE -ne 0 -or -not $dockerServerVersion) { throw 'Docker daemon is not available.' }
$backend = Split-Path -Parent $PSScriptRoot
$disposableOwner = if ($env:GITHUB_ACTIONS -eq 'true') {
    if ($env:TP_CI_OWNER -notmatch '^[0-9]+-[0-9]+$') { throw 'CI disposable ownership marker is missing or invalid.' }
    $env:TP_CI_OWNER
} else { 'local' }
Push-Location $backend
try {
    if (-not (Test-Path $Maven) -and -not (Get-Command $Maven -ErrorAction SilentlyContinue)) { throw 'Configured Maven executable was not found.' }
    Write-Host 'Compiling main and test sources before any database container is started.'
    $expectedTarget = [IO.Path]::GetFullPath((Join-Path $backend 'target'))
    foreach ($outputName in @('classes', 'test-classes')) {
        $outputPath = [IO.Path]::GetFullPath((Join-Path $expectedTarget $outputName))
        if ([IO.Path]::GetDirectoryName($outputPath) -ne $expectedTarget) { throw 'Build cleanup escaped backend/target.' }
        Remove-Item -LiteralPath $outputPath -Recurse -Force -ErrorAction SilentlyContinue
    }
    & $Maven -B -DskipTests test-compile
    if ($LASTEXITCODE -ne 0) { throw "Maven test-compile failed (exit $LASTEXITCODE)." }

    for ($attempt = 1; $attempt -le $Runs; $attempt++) {
        $runId = ([Guid]::NewGuid().ToString('N')).Substring(0, 12)
        $containerName = "tp-it-$runId"
        $database = "tp_it_${runId}_main"
        $rehearsalDatabase = "tp_it_${runId}_rehearsal"
        $backfillTestDatabase = "tp_it_${runId}_backfill"
        $username = "tp_$runId"
        $rootPassword = New-Secret
        $appPassword = New-Secret
        if ($env:GITHUB_ACTIONS -eq 'true') {
            Write-Output "::add-mask::$rootPassword"
            Write-Output "::add-mask::$appPassword"
        }
        $created = $false
        $containerId = $null
        $imageId = $null
        $hostname = $null
        $port = $null
        $networkMode = $null
        $mountCount = $null
        $tmpfsOptions = $null
        $mysqlVersion = '8.0.36'
        $mavenExitCode = $null
        $bootstrapExitCode = $null
        $cleanupComplete = $false
        $reportDirectory = Join-Path $backend "target/disposable-test-runs/$runId"
        $testReportDirectory = Join-Path $reportDirectory 'reports'
        New-Item -ItemType Directory -Path $testReportDirectory -Force | Out-Null
        try {
            Invoke-Docker run --detach --name $containerName --label 'travel-planner.test-disposable=true' --label "travel-planner.test-run=$runId" --label "travel-planner.ci-owner=$disposableOwner" --publish '127.0.0.1::3306' --tmpfs '/var/lib/mysql:rw,noexec,nosuid,size=1g' --env "MYSQL_ROOT_PASSWORD=$rootPassword" mysql:8.0.36 --default-authentication-plugin=mysql_native_password | Out-Null
            $created = $true
            $portEndpoint = (& docker port $containerName 3306/tcp | Out-String).Trim()
            if ($LASTEXITCODE -ne 0 -or $portEndpoint -notmatch '^127\.0\.0\.1:(\d+)$') { throw 'Could not verify dynamically published loopback MySQL port.' }
            $port = $Matches[1]

            $ready = $false
            for ($i = 0; $i -lt 60; $i++) {
                $previousErrorAction = $ErrorActionPreference
                try {
                    $ErrorActionPreference = 'SilentlyContinue'
                    & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot -Nse 'SELECT 1' *> $null
                    $readinessExitCode = $LASTEXITCODE
                }
                finally { $ErrorActionPreference = $previousErrorAction }
                if ($readinessExitCode -eq 0) { $ready = $true; break }
                Start-Sleep -Seconds 2
            }
            if (-not $ready) { throw 'Disposable MySQL did not become ready for authenticated root queries.' }

            $inspect = (& docker inspect $containerName | ConvertFrom-Json)[0]
            $containerId = $inspect.Id
            $tmpfs = $inspect.HostConfig.Tmpfs
            $tmpfsMount = if ($null -ne $tmpfs) { $tmpfs.PSObject.Properties['/var/lib/mysql'] } else { $null }
            $nonTmpfsDataMounts = @($inspect.Mounts | Where-Object { ($_.Destination -eq '/var/lib/mysql') -and ($_.Type -ne 'tmpfs') })
            $allMounts = @($inspect.Mounts)
            $networkMode = $inspect.HostConfig.NetworkMode
            $mountCount = $allMounts.Count
            $tmpfsOptions = if ($null -ne $tmpfsMount) { $tmpfsMount.Value } else { $null }
            $portBindingsJson = (& docker inspect --format '{{json .HostConfig.PortBindings}}' $containerName | Out-String).Trim()
            if ($LASTEXITCODE -ne 0 -or -not $portBindingsJson) { throw 'Could not read Docker port-binding metadata.' }
            $portBindings = $portBindingsJson | ConvertFrom-Json
            $bindings = @($portBindings.'3306/tcp')
            $imageId = $inspect.Image
            $containerLabelsJson = (& docker inspect --format '{{json .Config.Labels}}' $containerName | Out-String).Trim()
            if ($LASTEXITCODE -ne 0 -or -not $containerLabelsJson) { throw 'Could not read disposable ownership labels.' }
            $containerLabels = $containerLabelsJson | ConvertFrom-Json
            $disposableLabel = $containerLabels.PSObject.Properties['travel-planner.test-disposable'].Value
            $runLabel = $containerLabels.PSObject.Properties['travel-planner.test-run'].Value
            $invalidLabels = ($inspect.Config.Image -ne 'mysql:8.0.36') -or ($disposableLabel -ne 'true') -or ($runLabel -ne $runId)
            $invalidStorage = ($inspect.HostConfig.NetworkMode -eq 'host') -or ($null -eq $tmpfsMount) -or ($nonTmpfsDataMounts.Count -gt 0) -or ($allMounts.Count -gt 0)
            $invalidPort = ($bindings.Count -ne 1) -or ($bindings[0].HostIp -ne '127.0.0.1') -or ($port -notmatch '^\d+$')
            if ($invalidLabels -or $invalidStorage -or $invalidPort) {
                $bindingSummary = @($bindings | ForEach-Object { "$($_.HostIp):$($_.HostPort)" }) -join ','
                Write-Host "Disposable gate diagnostics: labels=$invalidLabels storage=$invalidStorage port=$invalidPort image=$($inspect.Config.Image) labels=$($containerLabelsJson) binding=$bindingSummary endpoint=$portEndpoint mountCount=$mountCount tmpfs=$tmpfsOptions network=$networkMode"
                throw 'Container ownership, network, loopback port binding, or tmpfs verification failed.'
            }
            $identity = (& docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot -Nse 'SELECT @@hostname, @@version').Trim().Split("`t")
            if ($LASTEXITCODE -ne 0 -or $identity.Count -ne 2 -or $identity[1] -notmatch '^8\.0\.36([.-]|$)') {
                throw 'Live MySQL version/hostname verification failed.'
            }
            $hostname = $identity[0]
            if ($hostname -ne $inspect.Config.Hostname) { throw 'MySQL hostname does not match the newly created Docker container identity.' }

            $escapedPassword = $appPassword.Replace("'", "''")
            $sql = "CREATE DATABASE ``$database`` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; CREATE DATABASE ``$rehearsalDatabase`` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; CREATE DATABASE ``$backfillTestDatabase`` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; CREATE USER '$username'@'%' IDENTIFIED BY '$escapedPassword'; GRANT ALL PRIVILEGES ON ``$database``.* TO '$username'@'%'; GRANT ALL PRIVILEGES ON ``$rehearsalDatabase``.* TO '$username'@'%'; GRANT ALL PRIVILEGES ON ``$backfillTestDatabase``.* TO '$username'@'%';"
            & docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot -e $sql *> $null
            if ($LASTEXITCODE -ne 0) { throw 'Failed to provision per-run schemas and a schema-scoped test user.' }

            $initialTables = (& docker exec --env "MYSQL_PWD=$rootPassword" $containerName mysql -uroot -Nse "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema IN ('$database', '$rehearsalDatabase', '$backfillTestDatabase')").Trim()
            if ($LASTEXITCODE -ne 0 -or $initialTables -ne '0') { throw 'All generated disposable schemas must be empty before tests.' }
            $appIdentity = (& docker exec --env "MYSQL_PWD=$appPassword" $containerName mysql --protocol=TCP --host=127.0.0.1 "--user=$username" "--database=$database" --batch --skip-column-names -e 'SELECT DATABASE(), CURRENT_USER(), @@hostname, @@version').Trim().Split("`t")
            $appIdentityMismatch = ($LASTEXITCODE -ne 0) -or ($appIdentity.Count -ne 4) -or ($appIdentity[0] -ne $database) -or (-not $appIdentity[1].StartsWith($username + '@')) -or ($appIdentity[2] -ne $hostname) -or ($appIdentity[3] -notmatch '^8\.0\.36([.-]|$)')
            if ($appIdentityMismatch) { throw 'Generated application credentials failed live disposable database identity verification.' }
            $backfillIdentity = (& docker exec --env "MYSQL_PWD=$appPassword" $containerName mysql --protocol=TCP --host=127.0.0.1 "--user=$username" "--database=$backfillTestDatabase" --batch --skip-column-names -e 'SELECT DATABASE(), CURRENT_USER(), @@hostname, @@version').Trim().Split("`t")
            $backfillIdentityMismatch = ($LASTEXITCODE -ne 0) -or ($backfillIdentity.Count -ne 4) -or ($backfillIdentity[0] -ne $backfillTestDatabase) -or (-not $backfillIdentity[1].StartsWith($username + '@')) -or ($backfillIdentity[2] -ne $hostname) -or ($backfillIdentity[3] -notmatch '^8\.0\.36([.-]|$)')
            if ($backfillIdentityMismatch) { throw 'Generated backfill test credentials failed live disposable database identity verification.' }

            $env:DESTINATION_BACKFILL_TEST_DATABASE = $backfillTestDatabase
            $env:DESTINATION_BACKFILL_TEST_URL = "jdbc:mysql://127.0.0.1:$port/${backfillTestDatabase}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8"
            $env:DESTINATION_BACKFILL_TEST_USERNAME = $username
            $env:DESTINATION_BACKFILL_TEST_PASSWORD = $appPassword
            $env:TP_TEST_RUN_ID = $runId
            $env:TP_TEST_MYSQL_HOSTNAME = $hostname
            $env:DB_TEST_DATABASE = $database
            $env:DB_TEST_URL = "jdbc:mysql://127.0.0.1:$port/${database}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8"
            $env:DB_TEST_USERNAME = $username
            $env:DB_TEST_PASSWORD = $appPassword
            $env:JPA_DISPOSABLE_REHEARSAL = 'true'
            $env:JPA_DISPOSABLE_JDBC_URL = "jdbc:mysql://127.0.0.1:$port/${rehearsalDatabase}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8"
            $env:JPA_DISPOSABLE_USERNAME = $username
            $env:JPA_DISPOSABLE_PASSWORD = $appPassword
            $env:JPA_DISPOSABLE_CONTAINER_ID = $inspect.Id
            Write-Host "Provisioning the empty JPA-owned main schema on verified disposable run $runId."
            & $Maven -B '-Dexec.mainClass=Travel_Planner.Travel_Planner.support.database.DisposableSchemaProvisioner' '-Dexec.classpathScope=test' org.codehaus.mojo:exec-maven-plugin:3.5.0:java
            $bootstrapExitCode = $LASTEXITCODE
            if ($bootstrapExitCode -ne 0) { throw "Disposable JPA schema provisioning failed (exit $bootstrapExitCode)." }
            Write-Host "Running Maven verify $attempt/$Runs against a new tmpfs-only MySQL disposable ($database)."
            $surefireReports = Join-Path $testReportDirectory 'surefire-reports'
            $failsafeReports = Join-Path $testReportDirectory 'failsafe-reports'
            $mavenVerifyArguments = @('-B', "-Dsurefire.reportsDirectory=$surefireReports", "-Dfailsafe.reportsDirectory=$failsafeReports")
            if ($TestProfile) { $mavenVerifyArguments += "-P$TestProfile" }
            if ($UnitTestFilter) { $mavenVerifyArguments += "-Dtest=$UnitTestFilter" }
            if ($IntegrationTestFilter) { $mavenVerifyArguments += "-Dit.test=$IntegrationTestFilter" }
            $mavenVerifyArguments += 'verify'
            & $Maven @mavenVerifyArguments
            $mavenExitCode = $LASTEXITCODE
            if ($mavenExitCode -ne 0) { throw "Maven verify failed on disposable run $attempt (exit $mavenExitCode)." }
        }
        finally {
            Remove-Item Env:TP_TEST_RUN_ID, Env:TP_TEST_MYSQL_HOSTNAME, Env:DB_TEST_DATABASE, Env:DB_TEST_URL, Env:DB_TEST_USERNAME, Env:DB_TEST_PASSWORD, Env:DESTINATION_BACKFILL_TEST_DATABASE, Env:DESTINATION_BACKFILL_TEST_URL, Env:DESTINATION_BACKFILL_TEST_USERNAME, Env:DESTINATION_BACKFILL_TEST_PASSWORD, Env:JPA_DISPOSABLE_REHEARSAL, Env:JPA_DISPOSABLE_JDBC_URL, Env:JPA_DISPOSABLE_USERNAME, Env:JPA_DISPOSABLE_PASSWORD, Env:JPA_DISPOSABLE_CONTAINER_ID -ErrorAction SilentlyContinue
            $totals = [PSCustomObject]@{ tests = 0; failures = 0; errors = 0; skipped = 0; reportFiles = 0 }
            $reportArchiveFailed = $false
            try {
                # GitHub log masking does not redact artifact files. Scrub per-run credentials too.
                foreach ($report in (Get-ChildItem $testReportDirectory -Recurse -File | Where-Object { $_.Extension -in @('.xml', '.txt') })) {
                    $content = [IO.File]::ReadAllText($report.FullName).Replace($rootPassword, '[REDACTED]').Replace($appPassword, '[REDACTED]')
                    $relativeReport = $report.FullName.Substring($testReportDirectory.Length + 1)
                    $publicReport = Join-Path $reportDirectory "public-reports/$relativeReport"
                    New-Item -ItemType Directory -Path (Split-Path -Parent $publicReport) -Force | Out-Null
                    [IO.File]::WriteAllText($publicReport, $content, [Text.UTF8Encoding]::new($false))
                }
                $totals = Get-TestReportTotals -ReportRoot $testReportDirectory
            }
            catch {
                $reportArchiveFailed = $true
                Write-Warning 'Could not publish sanitized test reports; cleanup will still proceed.'
            }
            if ($created) {
                $labelsJson = (& docker inspect --format '{{json .Config.Labels}}' $containerName 2>$null).Trim()
                if ($LASTEXITCODE -ne 0 -or -not $labelsJson) { throw 'Refusing cleanup: could not verify container ownership labels.' }
                $labels = $labelsJson | ConvertFrom-Json
                if ($labels.'travel-planner.test-disposable' -ne 'true' -or $labels.'travel-planner.test-run' -ne $runId) { throw 'Refusing cleanup: container ownership labels no longer match this run.' }
                Invoke-Docker rm --force --volumes $containerName | Out-Null
                $remainingOwned = @(& docker ps -a --filter "name=^/$containerName`$" --format '{{.ID}}')
                if ($LASTEXITCODE -ne 0) { throw 'Could not verify disposable container removal.' }
                if ($remainingOwned.Count -gt 0) { throw 'Owned disposable container still exists after cleanup.' }
                $cleanupComplete = $true
                Write-Host "Removed only this run's disposable container ($containerName)."
            }
            $record = [ordered]@{
                runId = $runId; containerName = $containerName; containerId = $containerId; mysqlHostname = $hostname; hostPort = $port
                dockerServerVersion = $dockerServerVersion; networkMode = $networkMode; mountCount = $mountCount
                loopbackOnlyPort = $true; mysqlDataTmpfs = $tmpfsOptions; initialSchemaTables = 0
                image = 'mysql:8.0.36'; imageId = $imageId
                mysqlVersion = $mysqlVersion; mainDatabase = $database; rehearsalDatabase = $rehearsalDatabase; backfillTestDatabase = $backfillTestDatabase
                mavenExecutable = $Maven; bootstrapExitCode = $bootstrapExitCode; mavenExitCode = $mavenExitCode; cleanupComplete = $cleanupComplete
                testTotals = $totals
            }
            $record | ConvertTo-Json -Depth 6 | Set-Content -Path (Join-Path $reportDirectory 'run-summary.json') -Encoding UTF8
            if ($reportArchiveFailed) { throw 'Sanitized test-report publication failed.' }
        }
    }
}
finally { Pop-Location }
