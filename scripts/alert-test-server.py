"""The real backend with an invented website, for the closed-app test. It never contacts a real website.

Usage: alert-test-server.py CERT KEY DATABASE [SECONDS_BETWEEN_CHECKS]
Phones use https port 8443. The test script controls the invented website on http://127.0.0.1:8088.
"""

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


services = Services(Config(database=database, cron_secret="", pairing_key=""), sleep=lambda _s: None,
                    fetcher=Fetcher(httpx.MockTransport(website), resolver=lambda _host: ["1.1.1.1"]))
services.db.execute("INSERT INTO sites (url, name, profile, visual_hours) VALUES ('https://practice.example/', 'Practice shop', '{}', 0)")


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
        elif self.path == "/queue":
            answer = "\n".join(f"{n['id']}|{n['at']:.0f}|{n['title']}" for n in services.db.all("SELECT * FROM notifications ORDER BY id"))
        self.send_response(200)
        self.end_headers()
        self.wfile.write(answer.encode())

    def log_message(self, *_args):
        pass


threading.Thread(target=schedule, daemon=True).start()
threading.Thread(target=HTTPServer(("127.0.0.1", 8088), Control).serve_forever, daemon=True).start()
uvicorn.run(create_app(services, run_scheduler=False), host="0.0.0.0", port=8443, ssl_certfile=cert, ssl_keyfile=key)
