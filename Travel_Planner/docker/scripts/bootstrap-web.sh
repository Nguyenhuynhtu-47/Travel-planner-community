#!/usr/bin/env bash
# ONE-TIME OWNER ACTION ONLY: sudo bash bootstrap-web.sh ubuntu
# Not invoked by CD. Brief maintenance window while replacing the existing directory.
set -euo pipefail
[[ $(id -u) == 0 ]] || { echo 'Run this bootstrap explicitly with sudo.' >&2; exit 1; }
deployer=${1:?deployment SSH user}
[[ $deployer =~ ^[a-z_][a-z0-9_-]*$ ]]
id "$deployer" >/dev/null
root=/opt/travel-planner
site=/var/www/travel-planner-web
[[ -d $site && ! -L $site && ! -e $root/web-current ]]
backup="$root/releases/web/bootstrap-$(date -u +%Y%m%dT%H%M%SZ)"
install -d -o "$deployer" -g "$deployer" -m 0755 "$root" "$root/releases" "$root/releases/web" "$root/releases/backend"
install -d -o "$deployer" -g "$deployer" -m 0750 "$root/incoming" "$root/state"
exec 9>"$root/deployment.lock"
chown "$deployer:$deployer" "$root/deployment.lock"
flock -w 30 9
[[ ! -e $backup ]]
restore() {
    local result=$?
    if [[ $result != 0 && -d $backup ]]; then
        if [[ -L $site ]]; then rm -- "$site"; fi
        if [[ -L $root/web-current ]]; then rm -- "$root/web-current"; fi
        if [[ ! -e $site ]]; then mv -- "$backup" "$site"; fi
        echo 'Bootstrap failed; original Web directory restored.' >&2
    fi
    exit "$result"
}
trap restore EXIT
mv -- "$site" "$backup"
ln -s "$backup" "$root/web-current"
chown -h "$deployer:$deployer" "$root/web-current"
ln -s "$root/web-current" "$site"
curl --fail --silent --show-error --connect-timeout 5 --max-time 20 --output /dev/null https://travel-planner-community.duckdns.org/
echo 'Bootstrap complete. Existing Nginx root is unchanged; CD switches only /opt/travel-planner/web-current.'
