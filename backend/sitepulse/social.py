"""Official adapters for Facebook Pages, Instagram professional accounts and LinkedIn.

A post leaves this server only when all of this is true at the same moment:
1. SOCIAL_PUBLISHING is "on" on the server. It is off by default.
2. The owner approved exactly this text, picture, account and time. Any change removes the approval.
3. The emergency stop is off.
4. The time has come. One post is sent at most once per account.
Account tokens are encrypted, never sent to the phone, and never written to a log.
"""

import hashlib
import hmac
import json
import secrets
from urllib.parse import urlencode

import httpx

from .providers import ProviderError

NETWORKS = ("facebook", "instagram", "linkedin")
SCOPES = {
    "facebook": "pages_show_list,pages_read_engagement,pages_manage_posts",
    "instagram": "pages_show_list,pages_read_engagement,instagram_basic,instagram_content_publish",
    "linkedin": "openid profile w_member_social",
}
LIMITS = {"facebook": 60_000, "instagram": 2_200, "linkedin": 3_000}
STATE_LIFETIME = 600
LATE_LIMIT = 24 * 3600


class Refused(Exception):
    """Safe to show."""


class Social:
    def __init__(self, db, notifier, clock, config, stopped, client: httpx.Client | None = None):
        self._db, self._notifier, self._clock, self._config, self._stopped = db, notifier, clock, config, stopped
        self._client = client or httpx.Client(timeout=40)
        self._carry_over()

    def _carry_over(self) -> None:
        """The first version kept all posts in one record. Safe to run twice, and by several instances at once."""
        for post in self._db.setting("social_posts", []):
            self._db.execute("INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO NOTHING", f"social_post:{post['id']}", json.dumps(post))
        self._db.execute("DELETE FROM settings WHERE key = ?", "social_posts")

    # --- setup -------------------------------------------------------------------------------------------------
    @property
    def live(self) -> bool:
        return self._config.social_publishing == "on"

    def _app(self, network: str) -> tuple[str, str]:
        c = self._config
        return (c.linkedin_id, c.linkedin_secret) if network == "linkedin" else (c.meta_id, c.meta_secret)

    def ready(self, network: str) -> bool:
        return all((*self._app(network), self._config.social_key, self._config.public_url))

    def _box(self):
        import base64

        from cryptography.fernet import Fernet
        return Fernet(base64.urlsafe_b64encode(hashlib.sha256(self._config.social_key.encode()).digest()))

    def _accounts(self) -> list[dict]:
        return self._db.setting("social_accounts", [])

    def accounts(self) -> list[dict]:
        """Without tokens."""
        return [{k: v for k, v in a.items() if k != "token"} for a in self._accounts()]

    def _token(self, account: dict) -> str:
        from cryptography.fernet import InvalidToken
        try:
            return self._box().decrypt(account["token"].encode()).decode()
        except InvalidToken as error:
            raise ProviderError("The saved access cannot be read any more. Connect the account again") from error

    def _call(self, method: str, url: str, **kwargs) -> httpx.Response:
        try:
            response = self._client.request(method, url, **kwargs)
        except httpx.HTTPError as error:
            raise ProviderError("The network could not be reached") from error
        if response.status_code in (401, 403):
            raise ProviderError("The network refused access. Connect the account again, or check the approval of your developer app")
        if response.status_code >= 400:
            raise ProviderError(f"The network answered HTTP {response.status_code}")
        return response

    def _graph(self, path: str) -> str:
        return f"https://graph.facebook.com/{self._config.meta_version}/{path}"

    # --- connecting --------------------------------------------------------------------------------------------
    def _redirect(self, network: str) -> str:
        return f"{self._config.public_url.rstrip('/')}/social/callback/{network}"

    def connect_url(self, network: str) -> str:
        if not self.ready(network):
            raise Refused("This network needs your own developer app first. See docs/SOCIAL_SETUP.md")
        state = secrets.token_urlsafe(24)
        states = [s for s in self._db.setting("social_states", []) if s["at"] > self._clock() - STATE_LIFETIME]
        self._db.set_setting("social_states", states + [{"hash": hashlib.sha256(state.encode()).hexdigest(), "network": network, "at": self._clock()}])
        query = {"client_id": self._app(network)[0], "redirect_uri": self._redirect(network), "state": state, "response_type": "code", "scope": SCOPES[network]}
        base = "https://www.linkedin.com/oauth/v2/authorization" if network == "linkedin" else f"https://www.facebook.com/{self._config.meta_version}/dialog/oauth"
        return f"{base}?{urlencode(query)}"

    def finish(self, network: str, code: str, state: str) -> list[str]:
        """Called by the network in the owner's browser. The one-time state proves that the phone started it."""
        wanted = hashlib.sha256(state.encode()).hexdigest()
        with self._db.transaction():
            states = self._db.setting("social_states", [])
            match = next((s for s in states if hmac.compare_digest(s["hash"], wanted) and s["network"] == network and s["at"] > self._clock() - STATE_LIFETIME), None)
            self._db.set_setting("social_states", [s for s in states if s is not match])
        if match is None:
            raise Refused("This connection attempt is unknown or too old. Start again in the app")
        found = self._linkedin_account(code) if network == "linkedin" else self._meta_accounts(network, code)
        if not found:
            raise Refused("No suitable account was found. Instagram needs a professional account that is linked to a Facebook Page")
        box, now = self._box(), self._clock()
        new = [{"id": f"{network}:{a['ref']}", "network": network, "ref": a["ref"], "name": a["name"], "connected_at": now,
                "expires_at": a.get("expires_at"), "token": box.encrypt(a["token"].encode()).decode()} for a in found]
        ids = {a["id"] for a in new}
        self._db.set_setting("social_accounts", [a for a in self._accounts() if a["id"] not in ids] + new)
        self._db.audit(now, "social", "social.connected", ", ".join(a["name"] for a in new))
        return [a["name"] for a in new]

    def _meta_accounts(self, network: str, code: str) -> list[dict]:
        app, secret = self._app(network)
        short = self._call("GET", self._graph("oauth/access_token"), params={
            "client_id": app, "client_secret": secret, "redirect_uri": self._redirect(network), "code": code}).json()["access_token"]
        user = self._call("GET", self._graph("oauth/access_token"), params={
            "grant_type": "fb_exchange_token", "client_id": app, "client_secret": secret, "fb_exchange_token": short}).json()["access_token"]
        fields = "id,name,access_token,instagram_business_account{id,username}"
        pages = self._call("GET", self._graph("me/accounts"), params={"fields": fields}, headers={"Authorization": f"Bearer {user}"}).json()["data"]
        if network == "facebook":
            return [{"ref": p["id"], "name": p["name"], "token": p["access_token"]} for p in pages]
        return [{"ref": p["instagram_business_account"]["id"], "name": "@" + p["instagram_business_account"].get("username", p["name"]), "token": p["access_token"]}
                for p in pages if p.get("instagram_business_account")]

    def _linkedin_account(self, code: str) -> list[dict]:
        app, secret = self._app("linkedin")
        token = self._call("POST", "https://www.linkedin.com/oauth/v2/accessToken", data={
            "grant_type": "authorization_code", "code": code, "client_id": app, "client_secret": secret, "redirect_uri": self._redirect("linkedin")}).json()
        me = self._call("GET", "https://api.linkedin.com/v2/userinfo", headers={"Authorization": f"Bearer {token['access_token']}"}).json()
        return [{"ref": f"urn:li:person:{me['sub']}", "name": me.get("name", "LinkedIn"), "token": token["access_token"], "expires_at": self._clock() + token["expires_in"]}]

    def disconnect(self, account_id: str) -> bool:
        left = [a for a in self._accounts() if a["id"] != account_id]
        changed = len(left) != len(self._accounts())
        self._db.set_setting("social_accounts", left)
        for post in self.posts():  # an approval for an account that is gone must not come back with a new connection
            if account_id in post["accounts"] and post["status"] in ("DRAFT", "APPROVED"):
                try:
                    self._save(post, accounts=[a for a in post["accounts"] if a != account_id], status="DRAFT", approval=None)
                except Refused:
                    pass  # it is being sent right now, and fails there because the access is gone
        return changed

    # --- posts -------------------------------------------------------------------------------------------------
    def posts(self) -> list[dict]:
        """Newest first."""
        found = [json.loads(r["value"]) for r in self._db.all("SELECT value FROM settings WHERE key LIKE ?", "social_post:%")]
        return sorted(found, key=lambda p: -p["id"])[:200]

    def _save(self, old: dict, **changes) -> dict:
        """Succeeds only if nobody changed the post since [old] was read, also across several server instances.

        So two schedulers can never send the same post, and "stop" never gets lost behind "send"."""
        new = old | changes
        if self._db.execute("UPDATE settings SET value = ? WHERE key = ? AND value = ?", json.dumps(new), f"social_post:{old['id']}", json.dumps(old)) != 1:
            raise Refused("The post was changed at the same moment. Look at it again")
        return new

    def _add(self, post: dict) -> dict:
        while True:
            new = {"id": max([p["id"] for p in self.posts()], default=0) + 1} | post
            if self._db.execute("INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO NOTHING", f"social_post:{new['id']}", json.dumps(new)) == 1:
                return new

    def _get(self, post_id: int) -> dict:
        post = next((p for p in self.posts() if p["id"] == post_id), None)
        if post is None:
            raise Refused("This post does not exist any more")
        return post

    @staticmethod
    def fingerprint(post: dict) -> str:
        """What the owner approves. Every part of it is shown in the preview."""
        parts = [post["text"], sorted(post["accounts"]), post["publish_at"], post["image"] or ""]
        return hashlib.sha256(json.dumps(parts, ensure_ascii=False).encode()).hexdigest()

    def problems(self, post: dict) -> list[str]:
        known, found = {a["id"]: a for a in self._accounts()}, []
        if not post["text"].strip():
            found.append("The text is empty")
        for account_id in post["accounts"]:
            account = known.get(account_id)
            if account is None:
                found.append("One account is no longer connected")
                continue
            if len(post["text"]) > LIMITS[account["network"]]:
                found.append(f"{account['name']}: the text is longer than {LIMITS[account['network']]} characters")
            if account["network"] == "instagram" and not post["image"]:
                found.append(f"{account['name']}: Instagram needs a picture")
            if account.get("expires_at") and account["expires_at"] < max(post["publish_at"], self._clock()):
                found.append(f"{account['name']}: the access ends before this time. Connect the account again")
        if not post["accounts"]:
            found.append("No account is chosen")
        return found

    def show(self, post: dict) -> dict:
        return {k: v for k, v in post.items() if k not in ("approval", "image")} | {
            "has_image": bool(post["image"]), "fingerprint": self.fingerprint(post), "problems": self.problems(post) if post["status"] in ("DRAFT", "APPROVED") else [],
            "waiting_for": self.may_send(post) if post["status"] == "APPROVED" else None}

    def write(self, post_id: int | None, text: str, accounts: list[str], publish_at: float, image: bytes | None, keep_image: bool) -> dict:
        old = self._get(post_id) if post_id else None
        if old and old["status"] not in ("DRAFT", "APPROVED", "FAILED"):
            raise Refused("A post that was sent cannot be changed")
        name = old["image"] if old and keep_image else None
        if image is not None:
            if not image.startswith(b"\xff\xd8\xff"):
                raise Refused("The picture must be a JPG")
            name = "social-" + secrets.token_hex(24) + ".jpg"
            self._db.execute("INSERT INTO files (name, data) VALUES (?, ?)", name, image)
        fields = {"text": text, "accounts": sorted(set(accounts)), "publish_at": publish_at, "image": name, "status": "DRAFT", "approval": None, "results": {}}
        saved = self._save(old, **fields) if old else self._add(fields | {"created_at": self._clock(), "stats": {}})
        if old and old["image"] and old["image"] != name:
            self._db.execute("DELETE FROM files WHERE name = ?", old["image"])
        return saved

    def approve(self, post_id: int, fingerprint: str) -> dict:
        post = self._get(post_id)
        if post["status"] not in ("DRAFT", "APPROVED"):
            raise Refused("This post is not waiting for an approval")
        if not hmac.compare_digest(self.fingerprint(post), fingerprint):
            raise Refused("The post was changed after you saw it. Look at it again")
        if problems := self.problems(post):
            raise Refused("; ".join(problems))
        return self._save(post, status="APPROVED", approval={"fingerprint": fingerprint, "at": self._clock()})

    def withdraw(self, post_id: int) -> dict:
        post = self._get(post_id)
        if post["status"] != "APPROVED":
            raise Refused("Only an approved post can be stopped")
        return self._save(post, status="DRAFT", approval=None)

    def delete(self, post_id: int) -> None:
        post = self._get(post_id)
        if post["status"] == "SENDING":
            raise Refused("This post is being sent")
        if self._db.execute("DELETE FROM settings WHERE key = ? AND value = ?", f"social_post:{post_id}", json.dumps(post)) != 1:
            raise Refused("The post was changed at the same moment. Look at it again")
        if post["image"]:
            self._db.execute("DELETE FROM files WHERE name = ?", post["image"])

    def mark_by_hand(self, post_id: int) -> dict:
        post = self._get(post_id)
        if post["status"] not in ("DRAFT", "APPROVED", "FAILED"):
            raise Refused("This post was already sent, or is being sent")
        return self._save(post, status="BY_HAND", approval=None, sent_at=self._clock())

    def image(self, post_id: int) -> bytes | None:
        name = next((p["image"] for p in self.posts() if p["id"] == post_id), None)
        row = self._db.one("SELECT data FROM files WHERE name = ?", name) if name else None
        return bytes(row["data"]) if row else None

    def public_image(self, name: str) -> bytes | None:
        """Instagram fetches the picture itself. It is reachable only while an approved post is being sent, under a name nobody can guess."""
        if not any(p["image"] == name and p["status"] == "SENDING" for p in self.posts()):
            return None
        row = self._db.one("SELECT data FROM files WHERE name = ?", name)
        return bytes(row["data"]) if row else None

    # --- sending -----------------------------------------------------------------------------------------------
    def may_send(self, post: dict) -> str | None:
        """None when the post may be sent now, otherwise the reason."""
        if not self.live:
            return "Publishing is switched off on the server"
        if self._stopped():
            return "Emergency stop is on"
        if post["status"] != "APPROVED" or not post["approval"] or post["approval"]["fingerprint"] != self.fingerprint(post):
            return "Not approved in this form"
        if post["publish_at"] > self._clock():
            return "The time has not come"
        if self._clock() - post["publish_at"] > LATE_LIMIT:
            return "The time has passed more than a day ago. Approve it again with a new time"
        return "; ".join(self.problems(post)) or None

    def run(self) -> None:
        for post in self.posts():
            if post["status"] == "APPROVED" and self.may_send(post) is None:
                try:
                    claimed = self._save(post, status="SENDING")
                except Refused:
                    continue  # another instance was faster, or the owner stopped it
                self._send(claimed)

    def _send(self, post: dict) -> None:
        # SENDING was saved before the first request. After a crash it stays that way for a person to check, and is never sent twice.
        known, results = {a["id"]: a for a in self._accounts()}, {}
        for account_id in post["accounts"]:
            account = known.get(account_id)
            if account is None:
                results[account_id] = {"ok": False, "error": "This account was disconnected"}
                post = self._save(post, results=dict(results))
                continue
            try:
                results[account_id] = {"ok": True, "ref": getattr(self, "_send_" + account["network"])(account, post)}
            except ProviderError as error:
                results[account_id] = {"ok": False, "error": str(error)}
            except (KeyError, ValueError, TypeError):
                results[account_id] = {"ok": False, "error": "The network answered in an unknown format. Check there whether the post exists"}
            post = self._save(post, results=dict(results))
        failed = [known[a]["name"] if a in known else "a removed account" for a, r in results.items() if not r["ok"]]
        self._save(post, status="PARTLY" if failed and len(failed) < len(results) else "FAILED" if failed else "SENT", sent_at=self._clock())
        self._db.audit(self._clock(), "social", "social.sent", f"post {post['id']}: {len(results) - len(failed)} of {len(results)} accounts")
        if failed:
            self._notifier.add("marketing", "HIGH", "A post could not be published", ", ".join(failed), "sitepulse://social", f"social:{post['id']}")

    def _send_facebook(self, account: dict, post: dict) -> str:
        headers = {"Authorization": f"Bearer {self._token(account)}"}
        if post["image"]:
            data = bytes(self._db.one("SELECT data FROM files WHERE name = ?", post["image"])["data"])
            answer = self._call("POST", self._graph(f"{account['ref']}/photos"), headers=headers, data={"caption": post["text"]}, files={"source": ("post.jpg", data, "image/jpeg")}).json()
            return answer.get("post_id") or answer["id"]
        return self._call("POST", self._graph(f"{account['ref']}/feed"), headers=headers, data={"message": post["text"]}).json()["id"]

    def _send_instagram(self, account: dict, post: dict) -> str:
        headers = {"Authorization": f"Bearer {self._token(account)}"}
        address = f"{self._config.public_url.rstrip('/')}/social/media/{post['image']}"
        container = self._call("POST", self._graph(f"{account['ref']}/media"), headers=headers, data={"image_url": address, "caption": post["text"]}).json()["id"]
        return self._call("POST", self._graph(f"{account['ref']}/media_publish"), headers=headers, data={"creation_id": container}).json()["id"]

    def _linkedin(self, account: dict) -> dict:
        return {"Authorization": f"Bearer {self._token(account)}", "LinkedIn-Version": self._config.linkedin_version, "X-Restli-Protocol-Version": "2.0.0"}

    def _send_linkedin(self, account: dict, post: dict) -> str:
        headers = self._linkedin(account)
        body = {"author": account["ref"], "commentary": _linkedin_text(post["text"]), "visibility": "PUBLIC", "lifecycleState": "PUBLISHED", "isReshareDisabledByAuthor": False,
                "distribution": {"feedDistribution": "MAIN_FEED", "targetEntities": [], "thirdPartyDistributionChannels": []}}
        if post["image"]:
            start = self._call("POST", "https://api.linkedin.com/rest/images?action=initializeUpload", headers=headers, json={"initializeUploadRequest": {"owner": account["ref"]}}).json()["value"]
            if httpx.URL(start["uploadUrl"]).host.rsplit(".", 2)[-2:] != ["linkedin", "com"]:
                raise ProviderError("LinkedIn named an unexpected upload address")
            data = bytes(self._db.one("SELECT data FROM files WHERE name = ?", post["image"])["data"])
            self._call("PUT", start["uploadUrl"], headers={"Authorization": headers["Authorization"]}, content=data)
            body["content"] = {"media": {"id": start["image"]}}
        return self._call("POST", "https://api.linkedin.com/rest/posts", headers=headers, json=body).headers["x-restli-id"]

    # --- numbers -----------------------------------------------------------------------------------------------
    def refresh_stats(self) -> list[str]:
        """Likes and comments of sent posts. Returns what could not be read."""
        known, gaps = {a["id"]: a for a in self._accounts()}, set()
        for post in self.posts()[:40]:
            stats = dict(post["stats"])
            for account_id, result in post["results"].items():
                account = known.get(account_id)
                if not result["ok"] or account is None:
                    continue
                if account["network"] == "linkedin":
                    gaps.add("LinkedIn does not let apps read the numbers of personal posts")
                    continue
                fields = "like_count,comments_count" if account["network"] == "instagram" else "reactions.summary(true).limit(0),comments.summary(true).limit(0)"
                try:
                    d = self._call("GET", self._graph(result["ref"]), params={"fields": fields}, headers={"Authorization": f"Bearer {self._token(account)}"}).json()
                    stats[account_id] = ({"likes": d["like_count"], "comments": d["comments_count"]} if account["network"] == "instagram" else
                                         {"likes": d["reactions"]["summary"]["total_count"], "comments": d["comments"]["summary"]["total_count"]}) | {"at": self._clock()}
                except (ProviderError, KeyError, TypeError, ValueError):
                    gaps.add(f"{account['name']}: the numbers could not be read")
            if stats != post["stats"]:
                self._save(post, stats=stats)
        return sorted(gaps)

    def expiring(self, days: int = 7) -> list[dict]:
        return [a for a in self.accounts() if a.get("expires_at") and a["expires_at"] - self._clock() < days * 86400]


def _linkedin_text(text: str) -> str:
    """LinkedIn reads these characters as formatting."""
    return "".join("\\" + c if c in "\\|{}@[]()<>*_~" else c for c in text)
