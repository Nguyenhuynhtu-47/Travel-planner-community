#!/usr/bin/env bash
# Runs on Ubuntu only, explicitly invoked by the verified CD workflow.
set -euo pipefail
umask 027
component=${1:?backend or web}
sha=${2:?commit SHA}
generation=${3:?CD run number}
operation=${4:?deploy or rollback}
release=${5:?run id and attempt}
[[ $component == backend || $component == web ]]
[[ $sha =~ ^[0-9a-f]{40}$ && $generation =~ ^[0-9]+$ ]]
[[ $operation == deploy || $operation == rollback ]]
[[ $release =~ ^[0-9]+-[0-9]+$ ]]
root=/opt/travel-planner
incoming="$root/incoming/$release-$component"
[[ -d $incoming && ! -L $incoming ]]
[[ $(realpath "$incoming") == "$incoming" ]]
mkdir -p "$root/state" "$root/releases/$component"
exec 9>"$root/deployment.lock"
flock -w 600 9
# One lock for Backend and Web, including invocations outside GitHub Actions.
state="$root/state/$component.json"
if [[ -f $state ]]; then
    prior_generation=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["generation"])' "$state")
    if (( generation < prior_generation )); then
        echo 'Refusing an older CD run after a newer delivery.' >&2
        exit 1
    fi
fi
cd "$incoming"
sha256sum --check SHA256SUMS
target="$root/releases/$component/$release"
[[ ! -e $target ]]
mkdir "$target"
changed=false
previous_web=''
previous_image=''
export TP_ENV_FILE="$root/secrets/.env.prod"
export TP_SECRET_DIR="$root/secrets"
# Optional host-owned file contains only TP_BACKEND_SUBNET, TP_BACKEND_GATEWAY,
# TP_TRUSTED_PROXIES; the operator may keep defaults by leaving it absent.
if [[ -f $root/network.env ]]; then
    while IFS='=' read -r key value; do
        case "$key" in
            TP_BACKEND_SUBNET|TP_BACKEND_GATEWAY|TP_TRUSTED_PROXIES) export "$key=$value" ;;
            ''|'#'*) ;;
            *) echo 'Unexpected network.env setting' >&2; exit 1 ;;
        esac
    done < "$root/network.env"
fi
dc() { docker compose --env-file /dev/null -p travel-planner -f "$root/compose.yaml" "$@"; }
health_backend() {
    local deadline=$((SECONDS + 300)) container status
    while (( SECONDS < deadline )); do
        container=$(dc ps -q backend)
        if [[ -n $container ]]; then
            status=$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}missing{{end}}' "$container")
            if [[ $status == healthy ]]; then
                [[ $(docker inspect --format '{{.Image}}' "$container") == "$(docker image inspect --format '{{.Id}}' "$TP_BACKEND_IMAGE")" ]] || return 1
                break
            fi
            if [[ $(docker inspect --format '{{.State.Status}}' "$container") == exited ]]; then
                return 1
            fi
        fi
        sleep 5
    done
    [[ ${status:-missing} == healthy ]] || return 1
    local url
    for url in http://127.0.0.1:8080/api/health https://travel-planner-community.duckdns.org/api/health; do
        curl --fail --silent --show-error --connect-timeout 5 --max-time 15 --retry 2 --retry-delay 2 "$url" |
            python3 -c 'import json,sys; assert json.load(sys.stdin).get("status")=="UP"'
    done
}
web_smoke() {
    local expected=$1 directory=$2
    curl --fail --silent --show-error --connect-timeout 5 --max-time 15 --retry 2 \
        "https://travel-planner-community.duckdns.org/_cd-release.json?release=$release" |
        python3 -c 'import json,sys; assert json.load(sys.stdin)["sha"]==sys.argv[1]' "$expected"
    local asset file served_hash expected_hash
    for asset in / /index.html /flutter_bootstrap.js /main.dart.js; do
        file=${asset#/}
        if [[ -z $file ]]; then file=index.html; fi
        expected_hash=$(sha256sum "$directory/$file" | cut -d ' ' -f 1)
        served_hash=$(curl --fail --silent --show-error --connect-timeout 5 --max-time 30 --retry 2 \
            "https://travel-planner-community.duckdns.org$asset?release=$release" | sha256sum | cut -d ' ' -f 1)
        [[ $served_hash == "$expected_hash" ]] || return 1
    done
}
rollback() {
    local result=$?
    trap - EXIT HUP INT TERM
    if [[ $result != 0 && $changed == true ]]; then
        echo 'Deployment failed; restoring the previous component version.' >&2
        if [[ $component == backend ]]; then
            cp "$target/previous-compose.yaml" "$root/compose.yaml.rollback"
            mv -f "$root/compose.yaml.rollback" "$root/compose.yaml"
            export TP_BACKEND_IMAGE="$previous_image"
            if dc up -d --no-build --pull never backend && health_backend; then
                echo 'Backend rollback health verified.' >&2
            else
                echo 'CRITICAL: Backend rollback health failed; operator intervention required.' >&2
            fi
        else
            ln -s "$previous_web" "$root/.web-current-$release-rollback"
            mv -Tf "$root/.web-current-$release-rollback" "$root/web-current"
            if [[ -f $previous_web/_cd-release.json ]]; then
                old_sha=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["sha"])' "$previous_web/_cd-release.json")
                if web_smoke "$old_sha" "$previous_web"; then
                    echo 'Web rollback smoke verified.' >&2
                else
                    echo 'CRITICAL: Web rollback smoke failed.' >&2
                fi
            elif curl --fail --silent --show-error --max-time 15 --output /dev/null https://travel-planner-community.duckdns.org/; then
                echo 'Bootstrap Web rollback HTTP health verified (no version marker).' >&2
            else
                echo 'CRITICAL: Bootstrap Web rollback HTTP health failed.' >&2
            fi
        fi
    fi
    exit "$result"
}
trap rollback EXIT
trap 'exit 130' INT
trap 'exit 143' TERM HUP

if [[ $component == backend ]]; then
    image=$(cat image.txt)
    [[ $image =~ ^ghcr.io/nguyenhuynhtu-47/travel-planner-community-backend@sha256:[0-9a-f]{64}$ ]]
    # Docker credentials are provisioned on the host by the owner, never uploaded by CD.
    # Pull before stopping anything. Public packages need no credential.
    docker pull --platform linux/amd64 "$image"
    [[ $(docker image inspect --format '{{.Os}}/{{.Architecture}}' "$image") == linux/amd64 ]]
    current_id=$(docker inspect --format '{{.Image}}' travel-planner-backend-1)
    previous_image="travel-planner-rollback:$release"
    docker image tag "$current_id" "$previous_image"
    cp "$root/compose.yaml" "$target/previous-compose.yaml"
    printf '%s\n' "$previous_image" > "$target/previous-image.txt"
    cp compose.yaml "$target/compose.yaml"
    export TP_BACKEND_IMAGE="$image"
    docker compose --env-file /dev/null -p travel-planner -f "$target/compose.yaml" config --quiet
    # Verify candidate still enforces deployment invariants without printing configuration.
    docker compose --env-file /dev/null -p travel-planner -f "$target/compose.yaml" config --format json |
        python3 -c '
import json,sys
s=json.load(sys.stdin)["services"]
assert set(s)=={"backend"}
b=s["backend"]; e=b["environment"]
assert e["SPRING_PROFILES_ACTIVE"]=="prod"
assert str(e["DB_SCHEMA_MODE"])=="validate"
assert str(e["APP_SEED_ENABLED"]).lower()=="false"
assert str(e["DB_BOOTSTRAP_ENABLED"]).lower()=="false"
assert b["user"]=="10001:10001"
assert all(v.get("read_only") for v in b["volumes"])
assert all(p["host_ip"]=="127.0.0.1" for p in b["ports"])
'
    changed=true
    cp "$target/compose.yaml" "$root/compose.yaml.next"
    mv -f "$root/compose.yaml.next" "$root/compose.yaml"
    dc up -d --no-build --pull never backend
    health_backend
    printf '%s\n' "$image" > "$target/image.txt"
else
    [[ -L /var/www/travel-planner-web && -L $root/web-current ]] || {
        echo 'Run the documented one-time Web symlink bootstrap first.' >&2; exit 1;
    }
    [[ $(readlink /var/www/travel-planner-web) == "$root/web-current" ]]
    previous_web=$(readlink -f /var/www/travel-planner-web)
    [[ $previous_web == "$root/releases/web/"* && -d $previous_web ]]
    python3 - "$target" <<'PY'
import pathlib,sys,tarfile
with tarfile.open('web.tar.gz') as archive:
    members=archive.getmembers()
    assert sum(m.size for m in members)<500*1024*1024
    for m in members:
        p=pathlib.PurePosixPath(m.name)
        assert not p.is_absolute() and '..' not in p.parts
        assert m.isdir() or m.isfile(), 'Links/devices are not permitted'
    archive.extractall(sys.argv[1],filter='data')
PY
    [[ -s $target/index.html && -s $target/main.dart.js && -s $target/flutter_bootstrap.js ]]
    python3 - "$target/_cd-release.json" "$sha" <<'PY'
import json,sys
assert json.load(open(sys.argv[1]))['sha']==sys.argv[2]
PY
    find "$target" -type d -exec chmod 0755 {} +
    find "$target" -type f -exec chmod 0644 {} +
    ln -s "$target" "$root/.web-current-$release"
    changed=true
    mv -Tf "$root/.web-current-$release" "$root/web-current"
    web_smoke "$sha" "$target"
fi

# Only advance the per-component server marker after successful health checks.
python3 - "$state" "$sha" "$generation" "$release" <<'PY'
import json,os,sys
path,sha,generation,release=sys.argv[1:]
with open(path+'.next','w') as stream:
    json.dump({'sha':sha,'generation':int(generation),'release':release},stream)
os.replace(path+'.next',path)
PY
changed=false
cp "$state" "$target/delivered.json"
echo "$component delivery and health checks succeeded: $sha"

# Keep current plus two recent successful releases and the immediate rollback target.
# Never touch unrelated images, containers, volumes, DB files or secrets.
python3 - "$root" "$component" "$target" "$previous_web" <<'PY'
import pathlib,shutil,subprocess,sys
root,component,current,previous=map(str,sys.argv[1:])
directory=pathlib.Path(root)/'releases'/component
items=sorted((p for p in directory.iterdir() if p.is_dir() and not p.is_symlink() and (p/'delivered.json').is_file()),key=lambda p:p.stat().st_mtime,reverse=True)
keep={str(p) for p in items[:3]}|{current,previous}
for p in items:
    if str(p) in keep or not p.name.replace('-','').isdigit():
        continue
    if component=='backend':
        for name in ('image.txt','previous-image.txt'):
            f=p/name
            if not f.is_file():
                continue
            image=f.read_text().strip()
            protected={q.read_text().strip() for d in items if str(d) in keep for q in (d/'image.txt',d/'previous-image.txt') if q.is_file()}
            if image in protected:
                continue
            if image.startswith(('ghcr.io/nguyenhuynhtu-47/travel-planner-community-backend@sha256:','travel-planner-rollback:')):
                result=subprocess.run(['docker','image','rm',image],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
                if result.returncode:
                    print('An old referenced image is still in use; retained for operator review.')
    if p.resolve().parent==directory.resolve():
        shutil.rmtree(p)
PY
# Remove only this validated incoming directory after delivery. Failure retains it for investigation.
rm -rf -- "$incoming"
