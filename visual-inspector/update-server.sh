#!/usr/bin/env bash
# Updates the visual inspector on its server, and undoes the change by itself if anything is worse afterwards.
#
#   sudo bash update-server.sh           checks everything and changes nothing
#   sudo bash update-server.sh --apply   updates
#
# It changes only the inspector's own Python files and restarts only the inspector. It never touches Caddy, the restaurant website,
# the token or the allowlist. It never prints the token.
set -euo pipefail

REPO=https://github.com/Premkumar8/SitePulse.git
VERSION=${VERSION:-feature/milestones-core}
BASE=b991f6d27c314e106050fb8d27e6d81102a1243e   # the version this server was set up from
PUBLIC=${PUBLIC:-https://sitepulse-inspector.duckdns.org}
RESTAURANT=${RESTAURANT:-https://amuthasurabirestaurant.in}
MIN_FREE_MB=${MIN_FREE_MB:-150}
APPLY=no; [ "${1:-}" = "--apply" ] && APPLY=yes
WORK=$(mktemp -d); trap 'rm -rf "$WORK"' EXIT
say() { echo "- $1"; }
stop() { echo; echo "STOPPED: $1"; echo "Nothing was changed."; exit 1; }

[ "$(id -u)" = 0 ] || stop "Run this with sudo."
for tool in git curl; do command -v $tool >/dev/null || stop "$tool is not installed."; done

echo "1. Finding the inspector"
PID=$(pgrep -f 'inspector\.mcp_server|inspector\.api' | while read -r p; do
  tr '\0' '\n' < "/proc/$p/environ" 2>/dev/null | grep -q '^INSPECTOR_TOKEN=' && { echo "$p"; break; }; done || true)
[ -n "$PID" ] || stop "The inspector is not running, or was set up in a way this script does not know."
GROUP=$(cat "/proc/$PID/cgroup")
if CONTAINER=$(grep -oE '[0-9a-f]{64}' <<<"$GROUP" | head -1) && [ -n "$CONTAINER" ]; then
  MODE=docker; NAME=$(docker inspect -f '{{.Name}}' "$CONTAINER" | tr -d /)
elif UNIT=$(grep -oE '[^/]+\.service' <<<"$GROUP" | tail -1) && [ -n "$UNIT" ]; then
  MODE=systemd; NAME=$UNIT
else stop "The inspector runs neither in Docker nor as a system service."; fi
DIR=$(readlink "/proc/$PID/cwd")/inspector          # as the inspector sees it
if [ $MODE = docker ]; then
  docker exec "$CONTAINER" test -f "$DIR/mcp_server.py" || stop "The inspector's files are not in $DIR."
  fetch() { docker cp -q "$CONTAINER:$DIR" "$1"; }
  put() { docker cp -q "$1/." "$CONTAINER:$DIR/"; }
  try() { docker cp -q "$1" "$CONTAINER:/tmp/sitepulse-next" && docker exec "$CONTAINER" sh -c "cd /tmp/sitepulse-next && python3 -c 'import inspector.mcp_server'"; }
  restart() { docker restart "$CONTAINER" >/dev/null; }
  drop() { docker exec -u 0 "$CONTAINER" rm -f "$DIR/$1"; }
else
  [ -f "$DIR/mcp_server.py" ] || stop "The inspector's files are not in $DIR."
  PYTHON=$(tr '\0' '\n' < "/proc/$PID/cmdline" | head -1)
  [[ $PYTHON == *python* ]] || PYTHON=$(dirname "$PYTHON")/python3
  fetch() { cp -a "$DIR" "$1"; }
  put() { cp "$1"/*.py "$DIR/"; }
  try() { (cd "$1" && INSPECTOR_TOKEN=x "$PYTHON" -c 'import inspector.mcp_server'); }
  restart() { systemctl restart "$NAME"; }
  drop() { rm -f "$DIR/$1"; }
fi
say "Found it: $NAME ($MODE), files in $DIR"

echo "2. Checking the server"
FREE=$(awk '/MemAvailable/ {print int($2 / 1024)}' /proc/meminfo)
say "Available memory: $FREE MB"
[ "$FREE" -ge "$MIN_FREE_MB" ] || stop "Less than $MIN_FREE_MB MB of memory is available. Try again at a quieter time."

restaurant_ok() { curl -fsS -m 20 "$RESTAURANT/api/items" 2>/dev/null | grep -q '"name"'; }
umask 077
tr '\0' '\n' < "/proc/$PID/environ" | sed -n 's/^INSPECTOR_TOKEN=\(.*\)$/header = "Authorization: Bearer \1"/p' > "$WORK/auth"
HOST=$(tr '\0' '\n' < "/proc/$PID/environ" | sed -n 's/^INSPECTOR_ALLOWED_HOSTS=//p' | cut -d, -f1 | tr -d ' ')
connector_ok() {
  curl -fsS -m 20 -K "$WORK/auth" -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' "$PUBLIC/mcp" \
    -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"update","version":"1"}}}' \
    2>/dev/null | grep -q serverInfo
}
wait_for() { for _ in $(seq 1 15); do "$1" && return 0; sleep 3; done; return 1; }
restaurant_ok || stop "The restaurant's menu does not answer right now. Solve that first."
say "Restaurant menu: working"
connector_ok || stop "The connector at $PUBLIC/mcp does not answer correctly right now."
say "Connector for Claude: working"

echo "3. Preparing the new version"
git clone -q "$REPO" "$WORK/repo"
NEW=$(git -C "$WORK/repo" rev-parse --verify -q "origin/$VERSION^{commit}" || git -C "$WORK/repo" rev-parse --verify "$VERSION^{commit}")
mkdir -p "$WORK/base" "$WORK/next"
git -C "$WORK/repo" archive "$BASE" visual-inspector/inspector | tar x -C "$WORK/base" --strip-components=1
git -C "$WORK/repo" archive "$NEW" visual-inspector/inspector | tar x -C "$WORK/next" --strip-components=1
fetch "$WORK/current"
for file in "$WORK"/next/inspector/*.py; do
  name=$(basename "$file")
  if [ -f "$WORK/current/$name" ] && [ -f "$WORK/base/inspector/$name" ] && ! cmp -s "$WORK/current/$name" "$WORK/base/inspector/$name"; then
    cmp -s "$WORK/current/$name" "$file" && continue
    # The server has its own changes in this file, so both sets of changes are combined.
    cp "$WORK/current/$name" "$WORK/merged"
    git merge-file -q "$WORK/merged" "$WORK/base/inspector/$name" "$file" || stop "$name was changed on this server in the same place as the update. Send this message to Claude."
    cat "$WORK/merged" > "$file"
    say "$name: kept the changes made on this server"
  fi
done
chmod -R a+rX "$WORK/next"; chmod a+x "$WORK"
try "$WORK/next" || stop "The new version does not start with the software on this server."
say "Version ${NEW:0:7} is ready and loads correctly"

if [ $APPLY = no ]; then
  echo; echo "Everything is fine. Nothing was changed yet. To update, run the same command with --apply at the end."; exit 0
fi

echo "4. Updating"
BACKUP=/var/backups/sitepulse-inspector-$(date +%Y%m%d-%H%M%S)
mkdir -p "$BACKUP"; cp -a "$WORK/current/." "$BACKUP/"
say "Backup: $BACKUP"
undo() {
  echo; echo "PROBLEM: $1. Going back to the previous version."
  # Files that only the new version has are removed too, so that exactly the previous version remains.
  for file in "$WORK"/next/inspector/*.py; do name=$(basename "$file"); [ -e "$BACKUP/$name" ] || drop "$name"; done
  put "$BACKUP"; restart
  if wait_for connector_ok; then echo "The previous version is running again."; else echo "The connector still does not answer. Look at the logs of $NAME."; fi
  exit 1
}
put "$WORK/next/inspector" || undo "The files could not be copied"
restart || undo "The restart failed"
wait_for connector_ok || undo "The connector does not answer after the update"
say "Connector for Claude: working"

FOUND=no
for path in /api/inspect /mcp/api/inspect; do
  if curl -fsS -m 100 -K "$WORK/auth" -H 'Content-Type: application/json' "$PUBLIC$path" \
      -d "{\"url\":\"https://$HOST/\",\"include_screenshot\":true}" 2>/dev/null | grep -q '"screenshot_base64":"'; then FOUND=$path; break; fi
done
wait_for restaurant_ok || undo "The restaurant's menu stopped answering"
say "Restaurant menu: working"
if [ $FOUND = no ]; then undo "No screenshot came back"; fi
say "Real screenshot received through $FOUND"
if [ $MODE = docker ]; then
  # A container that is created again starts from its image, so the image gets the new files as well.
  IMAGE=$(docker inspect -f '{{.Config.Image}}' "$CONTAINER"); RUNAS=$(docker inspect -f '{{.Config.User}}' "$CONTAINER")
  printf 'FROM %s\nCOPY --chmod=a+rX inspector/ %s/\n' "$IMAGE" "$DIR" > "$WORK/next/Dockerfile"
  if [[ $IMAGE != sha256:* ]] && docker tag "$IMAGE" "sitepulse-inspector-backup:$(date +%s)" && DOCKER_BUILDKIT=1 docker build -q -t "$IMAGE" "$WORK/next" >/dev/null; then
    say "The image is updated too"
  else say "Note: the image was not updated. Recreating the container (user ${RUNAS:-root}) would bring the old version back."; fi
fi
echo; echo "DONE. The inspector now returns real screenshots."
