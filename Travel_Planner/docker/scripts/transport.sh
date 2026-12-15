#!/usr/bin/env bash
# Source on a GitHub-hosted runner. Never enable shell tracing here.
set -euo pipefail
[[ ${EC2_HOST:?} =~ ^[a-zA-Z0-9][a-zA-Z0-9.-]*$ ]]
[[ ${EC2_USER:?} =~ ^[a-z_][a-z0-9_-]*$ ]]
[[ -n ${EC2_SSH_KEY:?} && -n ${EC2_KNOWN_HOSTS:?} ]]
umask 077
ssh_dir="$RUNNER_TEMP/tp-cd-ssh"
mkdir -p "$ssh_dir"
printf '%s\n' "$EC2_SSH_KEY" > "$ssh_dir/key"
printf '%s\n' "$EC2_KNOWN_HOSTS" > "$ssh_dir/known_hosts"
cat > "$ssh_dir/config" <<EOF
Host production
  HostName $EC2_HOST
  User $EC2_USER
  Port 22
  IdentityFile $ssh_dir/key
  UserKnownHostsFile $ssh_dir/known_hosts
  StrictHostKeyChecking yes
  IdentitiesOnly yes
  BatchMode yes
  ConnectTimeout 15
  ConnectionAttempts 2
  ServerAliveInterval 15
  ServerAliveCountMax 3
EOF
unset EC2_SSH_KEY EC2_KNOWN_HOSTS
export TP_SSH_CONFIG="$ssh_dir/config"
printf 'TP_SSH_CONFIG=%s\n' "$TP_SSH_CONFIG" >> "$GITHUB_ENV"
