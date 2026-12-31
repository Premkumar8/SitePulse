#!/usr/bin/env bash
# Practises the inspector update on a throwaway machine: the old version in a container, the real update script, a simulated restaurant.
# No real server is contacted. Usage: inspector-update-rehearsal.sh OUTPUT_DIR   (needs docker and sudo without password)
set -u
OUT=$1 ROOT=$(cd "$(dirname "$0")/.." && pwd) FAILED=0 OLD=b991f6d27c314e106050fb8d27e6d81102a1243e
mkdir -p "$OUT"; REPORT=$OUT/rehearsal.txt; : > "$REPORT"
say() { echo "$1" | tee -a "$REPORT"; }; pass() { say "PASS $1"; }; fail() { say "FAIL $1"; FAILED=1; }
WORK=$(mktemp -d); TOKEN=$(openssl rand -hex 24); echo "::add-mask::$TOKEN"
git clone -q "$ROOT" "$WORK/repo" 2>/dev/null; git -C "$WORK/repo" checkout -q $OLD || { fail "the old version is found"; exit 1; }
docker build -q -t practice-inspector "$WORK/repo/visual-inspector" >/dev/null
docker run -d --name practice-inspector --memory 1g --memory-swap 2g -p 127.0.0.1:8080:8080 -e INSPECTOR_TOKEN="$TOKEN" -e INSPECTOR_ALLOWED_HOSTS=books.toscrape.com practice-inspector >/dev/null
cat > "$WORK/menu.py" <<'P'
import http.server, os, sys
class Menu(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        broken = os.path.exists(sys.argv[1]); self.send_response(500 if broken else 200); self.end_headers(); self.wfile.write(b"" if broken else b'[{"name":"simulated dish"}]')
    def log_message(self, *a): pass
http.server.HTTPServer(("127.0.0.1", 9000), Menu).serve_forever()
P
python3 "$WORK/menu.py" "$WORK/broken" & MENU=$!; trap 'kill $MENU 2>/dev/null; docker rm -f practice-inspector >/dev/null 2>&1' EXIT; sleep 8
files() { docker exec practice-inspector sh -c 'cat /app/inspector/*.py' | sha256sum | cut -c1-16; }
update() { sudo env PUBLIC=http://127.0.0.1:8080 RESTAURANT=http://127.0.0.1:9000 VERSION="${VERSION:-feature/reliable-alerts}" bash "$ROOT/visual-inspector/update-server.sh" "$@" 2>&1 | tee "$WORK/log" | sed 's/^/    /' | tee -a "$REPORT"; return "${PIPESTATUS[0]}"; }
BEFORE=$(files)

say "--- 1. check only"
if update && [ "$(files)" = "$BEFORE" ]; then pass "the check finishes and changes nothing"; else fail "the check finishes and changes nothing"; fi

say "--- 2. the simulated restaurant already has a problem"
touch "$WORK/broken"; if update --apply; then fail "the update refuses to start"; elif [ "$(files)" = "$BEFORE" ]; then pass "the update refuses to start and changes nothing"; else fail "nothing changed"; fi; rm "$WORK/broken"

say "--- 3. the simulated restaurant fails during the update"
STARTED=$(docker inspect -f '{{.State.StartedAt}}' practice-inspector)
( while [ "$(docker inspect -f '{{.State.StartedAt}}' practice-inspector)" = "$STARTED" ]; do sleep 0.3; done; touch "$WORK/broken" ) &
if update --apply; then fail "the update goes back by itself"; else grep -q "The previous version is running again" "$WORK/log" && pass "the update goes back by itself" || fail "the update goes back by itself"; fi
if [ "$(files)" = "$BEFORE" ]; then pass "the old files are back, byte for byte"; else fail "the old files are back, byte for byte"; fi; rm -f "$WORK/broken"

say "--- 4. a normal update"
if update --apply && [ "$(files)" != "$BEFORE" ]; then pass "the update finishes"; else fail "the update finishes"; fi
if grep -q "$TOKEN" "$WORK/log" "$REPORT"; then fail "the token is never printed"; else pass "the token is never printed"; fi
sleep 5; ALLOWED=$(docker inspect -f '{{range .Config.Env}}{{println .}}{{end}}' practice-inspector | grep ALLOWED); [ "$ALLOWED" = "INSPECTOR_ALLOWED_HOSTS=books.toscrape.com" ] && pass "the list of allowed websites is unchanged" || fail "the list of allowed websites is unchanged"
cat > "$WORK/count.py" <<P
import sys; sys.path.insert(0, "$ROOT/backend")
from sitepulse.inspector import InspectorClient
r = InspectorClient("http://127.0.0.1:8080", "$TOKEN").inspect("https://books.toscrape.com/", "oneplus7", ["Books to Scrape"], 90)
d = "; ".join(f["detail"] for f in r["findings"]); print(r["state"], d); sys.exit(0 if r["state"] == "FAIL" and "20 products visible" in d and r["png"] else 1)
P
if COUNT=$(python3 "$WORK/count.py" 2>&1); then pass "after the update products are counted on a real page ($COUNT)"; else fail "after the update products are counted ($COUNT)"; fi
docker restart practice-inspector >/dev/null; sleep 8; if python3 "$WORK/count.py" >/dev/null 2>&1; then pass "it still works after a restart"; else fail "it still works after a restart"; fi
say "INFO memory: $(docker stats --no-stream --format '{{.MemUsage}}' practice-inspector), stopped for lack of memory: $(docker inspect -f '{{.State.OOMKilled}}' practice-inspector)"
exit $FAILED
