"""The real backend with an invented website, for the closed-app test. It never contacts a real website.

Usage: alert-test-server.py CERT KEY DATABASE [SECONDS_BETWEEN_CHECKS]
Phones use https port 8443. The test script controls the invented website on http://127.0.0.1:8088.
"""

import json
import logging
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path

import httpx
import uvicorn

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "backend"))
from sitepulse.api import Services, create_app  # noqa: E402
from sitepulse.config import Config  # noqa: E402
from sitepulse.net import Fetcher  # noqa: E402

cert, key, database = sys.argv[1:4]
period = float(sys.argv[4]) if len(sys.argv) > 4 else 900
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(message)s")
broken = threading.Event()


def website(_request):
    return httpx.Response(500, text="simulated failure") if broken.is_set() else httpx.Response(200, text="Practice shop")


sent = []


def network(request):
    """A simulated Facebook. It counts every request, so the test can prove that nothing leaves without approval."""
    sent.append(request.url.path)
    return httpx.Response(200, json={"id": "77_1"})


config = Config(database=database, cron_secret="", pairing_key="", social_publishing="on", social_key="only-for-this-test-0123456789abcdef",
                public_url="https://10.0.2.2:8443", meta_id="test", meta_secret="test")
services = Services(config, sleep=lambda _s: None, social_client=httpx.Client(transport=httpx.MockTransport(network)),
                    fetcher=Fetcher(httpx.MockTransport(website), resolver=lambda _host: ["1.1.1.1"]))
services.db.execute("INSERT INTO sites (url, name, profile, visual_hours) VALUES ('https://practice.example/', 'Practice shop', '{}', 0)")

services.db.set_setting("social_accounts", [{"id": "facebook:77", "network": "facebook", "ref": "77", "name": "Practice Page", "connected_at": time.time(),
                                             "expires_at": None, "token": services.social._box().encrypt(b"not-a-real-token").decode()}])


def schedule():
    while True:
        services.db.execute("UPDATE sites SET next_check_at = 0")
        services.monitor.run_once()
        logging.info("CHECK broken=%s next in %ss", broken.is_set(), period)
        time.sleep(period)


class Control(BaseHTTPRequestHandler):
    def do_GET(self):
        answer = "ok"
        if self.path == "/break":
            broken.set()
        elif self.path == "/fix":
            broken.clear()
        elif self.path == "/code":
            answer = services.new_pairing_code()
        elif self.path == "/sent":
            services.social.run()
            answer = str(len(sent))
        elif self.path == "/queue":
            answer = "\n".join(f"{n['id']}|{n['at']:.0f}|{n['title']}" for n in services.db.all("SELECT * FROM notifications ORDER BY id"))
        self.send_response(200)
        self.end_headers()
        self.wfile.write(answer.encode())

    def log_message(self, *_args):
        pass


threading.Thread(target=schedule, daemon=True).start()
threading.Thread(target=HTTPServer(("127.0.0.1", 8088), Control).serve_forever, daemon=True).start()
app = create_app(services, run_scheduler=False)

# A simulated AI provider with fixed answers. It leaves out the hashtags, as real models often do.
POST = {
    "linkedin": "A waiter tells a table that the pasta they ordered is already finished. The guests have to look back at the menu to find something else to eat.\n\n"
                "When a dish runs out, somebody has to cross it out by hand or explain it at every table. This takes time away from the guests.\n\n"
                "With a QR menu, the kitchen can mark a dish as sold out in seconds. Guests see it on their phones before they choose.\n\nWhat do your guests ask for most?",
    "facebook": "Sold out at eight, and the next table still orders it. Every restaurant knows this evening.\n\nWith a QR menu you mark a dish as sold out in seconds, and nobody has to cross it out by hand.",
    "instagram": "The pasta is finished, and the guests have already ordered it.\n\nWith a QR menu you mark a dish as sold out in seconds. Guests see it before they choose.",
    "headline": "The pasta is finished", "subline": "Mark dishes as sold out in seconds",
}


@app.post("/ai/chat/completions")
def simulated_ai(body: dict):
    system = body["messages"][0]["content"]
    if "You plan social media posts" in system:
        answer = json.dumps({"ideas": [{"feature": 4, "scene": "A waiter tells a table that a dish is finished.", "message": "Guests see it before they order."}]})
    else:
        answer = json.dumps(POST) if "response_format" in body else "Ready"
    return {"choices": [{"message": {"content": answer}}]}


uvicorn.run(app, host="0.0.0.0", port=8443, ssl_certfile=cert, ssl_keyfile=key)
