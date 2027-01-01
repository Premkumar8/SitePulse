"""Notification queue. Phones can always read it. Firebase push is added when credentials exist."""

import json
import time

import httpx

DEDUPE_SECONDS = 6 * 3600
MAX_ATTEMPTS = 5


class Notifier:
    def __init__(self, db, clock=time.time, push=None):
        self._db, self._clock, self._push = db, clock, push

    def add(self, kind: str, severity: str, title: str, body: str, link: str = "", dedupe: str = "") -> bool:
        """Queues a message. Returns False when the same message was already queued recently."""
        now, dedupe = self._clock(), dedupe or f"{kind}:{title}"
        with self._db.transaction():
            if self._db.one("SELECT id FROM notifications WHERE dedupe = ? AND at > ?", dedupe, now - DEDUPE_SECONDS):
                return False
            self._db.execute(
                "INSERT INTO notifications (at, kind, severity, title, body, link, dedupe) VALUES (?, ?, ?, ?, ?, ?, ?)",
                now, kind, severity, title, body, link, dedupe)
        return True

    def in_quiet_hours(self) -> bool:
        """Quiet hours are stored in UTC as {"from": 22, "to": 7}."""
        quiet = self._db.setting("quiet_hours")
        if not quiet or quiet["from"] == quiet["to"]:
            return False
        hour = time.gmtime(self._clock()).tm_hour
        start, end = quiet["from"], quiet["to"]
        return start <= hour < end if start < end else hour >= start or hour < end

    def deliver(self) -> None:
        if self._push is None:
            return
        quiet = self.in_quiet_hours()
        tokens = [d["push_token"] for d in self._db.all("SELECT push_token FROM devices WHERE push_token IS NOT NULL")]
        for n in self._db.all("SELECT * FROM notifications WHERE push_status = 'QUEUED' ORDER BY id LIMIT 50"):
            if quiet and n["severity"] != "CRITICAL":
                continue
            if not tokens:
                status = "NO_DEVICE"
            else:
                sent = [self._push(t, n) for t in tokens]
                status = "SENT" if any(sent) else "FAILED" if n["attempts"] + 1 >= MAX_ATTEMPTS else "QUEUED"
            self._db.execute("UPDATE notifications SET push_status = ?, attempts = attempts + 1 WHERE id = ?", status, n["id"])


class FirebasePush:
    """Firebase Cloud Messaging HTTP v1."""

    def __init__(self, credentials: str, client: httpx.Client | None = None):
        """credentials is the service account JSON itself, or the path of its file."""
        if credentials.lstrip().startswith("{"):
            self._account = json.loads(credentials)
        else:
            with open(credentials, encoding="utf-8") as f:
                self._account = json.load(f)
        self.project_id = self._account["project_id"]
        self._client = client or httpx.Client(timeout=15)
        self._token, self._expires = "", 0.0

    def _access_token(self) -> str:
        import base64

        from cryptography.hazmat.primitives import hashes, serialization
        from cryptography.hazmat.primitives.asymmetric import padding

        now = int(time.time())
        if now < self._expires - 60:
            return self._token

        def b64(raw: bytes) -> bytes:
            return base64.urlsafe_b64encode(raw).rstrip(b"=")

        claims = {"iss": self._account["client_email"], "scope": "https://www.googleapis.com/auth/firebase.messaging",
                  "aud": self._account["token_uri"], "iat": now, "exp": now + 3600}
        unsigned = b64(b'{"alg":"RS256","typ":"JWT"}') + b"." + b64(json.dumps(claims).encode())
        key = serialization.load_pem_private_key(self._account["private_key"].encode(), password=None)
        assertion = unsigned + b"." + b64(key.sign(unsigned, padding.PKCS1v15(), hashes.SHA256()))
        response = self._client.post(self._account["token_uri"], data={
            "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": assertion.decode()})
        response.raise_for_status()
        self._token, self._expires = response.json()["access_token"], now + response.json()["expires_in"]
        return self._token

    def __call__(self, push_token: str, n: dict) -> bool:
        try:
            response = self._client.post(
                f"https://fcm.googleapis.com/v1/projects/{self._account['project_id']}/messages:send",
                headers={"Authorization": f"Bearer {self._access_token()}"},
                json={"message": {
                    "token": push_token,
                    # Only a wake-up call. The app fetches the text itself, so website names do not pass through Google.
                    "data": {"id": str(n["id"])},
                    # A recovery is as urgent as the outage: "normal" would wait until the phone wakes up.
                    "android": {"priority": "high" if n["severity"] in ("CRITICAL", "HIGH") or n["kind"] in ("resolved", "test") else "normal",
                                "ttl": "86400s"},
                }})
            return response.status_code == 200
        except (httpx.HTTPError, KeyError, ValueError):
            return False
