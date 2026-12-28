import base64
import json
from urllib.parse import parse_qs, urlsplit

import httpx
import pytest

from .conftest import client_for

JPG = b"\xff\xd8\xff\xe0picture"


class Networks:
    """Simulated Meta and LinkedIn. No request in these tests leaves the computer."""

    def __init__(self):
        self.sent, self.fail, self.media_check = [], set(), None

    def __call__(self, request):
        url, path = request.url, request.url.path
        body = request.content.decode("latin1")
        if path.endswith("/oauth/access_token"):
            assert request.url.params["client_secret"] == "meta-secret"
            return httpx.Response(200, json={"access_token": "user-token"})
        if path.endswith("/me/accounts"):
            return httpx.Response(200, json={"data": [{"id": "77", "name": "Eagle", "access_token": "page-token", "instagram_business_account": {"id": "88", "username": "eagle"}}, {"id": "78", "name": "Other", "access_token": "p2"}]})
        if url.host == "www.linkedin.com":
            return httpx.Response(200, json={"access_token": "li-token", "expires_in": 5_184_000})
        if path == "/v2/userinfo":
            return httpx.Response(200, json={"sub": "abc", "name": "Prem"})
        if request.method == "GET":
            return httpx.Response(200, json={"like_count": 5, "comments_count": 2, "reactions": {"summary": {"total_count": 9}}, "comments": {"summary": {"total_count": 1}}})
        network = "linkedin" if "linkedin" in url.host else "instagram" if "/88/" in path else "facebook"
        if network in self.fail:
            return httpx.Response(500)
        if path.endswith("/rest/images"):
            return httpx.Response(200, json={"value": {"uploadUrl": "https://www.linkedin.com/upload/1", "image": "urn:li:image:1"}})
        if path.endswith("/media"):
            self.media_check(parse_qs(body)["image_url"][0])
            return httpx.Response(200, json={"id": "container"})
        self.sent.append((network, path, request.headers.get("authorization"), body, dict(request.headers)))
        return httpx.Response(201, json={"id": f"{network}-1"}, headers={"x-restli-id": "urn:li:share:1"})


@pytest.fixture
def networks(services):
    net = Networks()
    for name, value in {"social_key": "k" * 32, "public_url": "https://sp.example", "meta_id": "m", "meta_secret": "meta-secret", "linkedin_id": "l", "linkedin_secret": "s", "social_publishing": "on"}.items():
        object.__setattr__(services.config, name, value)
    services.social._client = client_for(lambda r: httpx.Response(200) if r.url.path == "/upload/1" else net(r))
    return net


def connect(api, network):
    url = api.post(f"/v1/social/connect/{network}").json()["url"]
    state = parse_qs(urlsplit(url).query)["state"][0]
    return api.get(f"/social/callback/{network}", params={"code": "c", "state": state}).text, state


def draft(api, world, accounts, **extra):
    return api.put("/v1/social/posts", json={"text": "Hello (all)", "accounts": accounts, "publish_at": world.now + 600} | extra).json()


def approve(api, post):
    return api.post(f"/v1/social/posts/{post['id']}/approve", json={"fingerprint": post["fingerprint"]})


def test_connecting_needs_the_one_time_state_and_never_shows_tokens(world, services, api, networks):
    assert "unknown or too old" in api.get("/social/callback/facebook", params={"code": "c", "state": "guess"}).text
    text, state = connect(api, "facebook")
    assert "Eagle, Other" in text
    assert "unknown or too old" in api.get("/social/callback/facebook", params={"code": "c", "state": state}).text
    connect(api, "instagram"), connect(api, "linkedin")
    answer = api.get("/v1/social").text
    assert "token" not in answer and "@eagle" in answer
    stored = json.dumps(services.db.setting("social_accounts"))
    assert "page-token" not in stored and "li-token" not in stored


def test_nothing_is_sent_without_approval_time_and_master_switch(world, services, api, networks):
    connect(api, "facebook")
    post = draft(api, world, ["facebook:77"])
    world.now += 700
    services.monitor.tick()
    assert networks.sent == []  # not approved
    world.now -= 700
    assert approve(api, post).json()["waiting_for"] == "The time has not come"
    services.monitor.tick()
    assert networks.sent == []  # too early
    world.now += 700
    object.__setattr__(services.config, "social_publishing", "")
    services.monitor.tick()
    assert networks.sent == []  # master switch, off by default
    object.__setattr__(services.config, "social_publishing", "on")
    api.put("/v1/emergency-stop", json={"on": True})
    services.monitor.tick()
    assert networks.sent == []  # emergency stop
    api.put("/v1/emergency-stop", json={"on": False})
    services.monitor.tick()
    services.monitor.tick()
    assert [s[0] for s in networks.sent] == ["facebook"]  # exactly once
    assert networks.sent[0][2] == "Bearer page-token"
    assert api.get("/v1/social").json()["posts"][0]["status"] == "SENT"


def test_publishing_is_off_by_default(services):
    assert services.social.live is False


def test_every_change_removes_the_approval(world, services, api, networks):
    connect(api, "facebook")
    post = draft(api, world, ["facebook:77"])
    approve(api, post)
    changed = draft(api, world, ["facebook:77"], id=post["id"], text="Something else")
    assert changed["status"] == "DRAFT"
    assert approve(api, post).status_code == 409  # the old preview cannot approve the new text
    # Even a change behind the back of the API is not sent.
    approve(api, changed)
    stored = services.db.setting(f"social_post:{post['id']}")
    services.db.set_setting(f"social_post:{post['id']}", stored | {"text": "Manipulated"})
    world.now += 700
    services.monitor.tick()
    assert networks.sent == []


def test_instagram_picture_is_public_only_while_it_is_sent(world, services, api, networks):
    connect(api, "instagram")
    assert "Instagram needs a picture" in draft(api, world, ["instagram:88"])["problems"][0]
    post = draft(api, world, ["instagram:88"], image=base64.b64encode(JPG).decode())
    name = services.social.posts()[0]["image"]
    assert api.get(f"/social/media/{name}").status_code == 404
    seen = []
    networks.media_check = lambda url: seen.append((url, api.get(urlsplit(url).path)))
    approve(api, post)
    world.now += 700
    services.monitor.tick()
    assert seen[0][0] == f"https://sp.example/social/media/{name}" and seen[0][1].content == JPG
    assert api.get(f"/social/media/{name}").status_code == 404


def test_linkedin_post_with_picture(world, services, api, networks):
    connect(api, "linkedin")
    post = draft(api, world, ["linkedin:urn:li:person:abc"], image=base64.b64encode(JPG).decode())
    approve(api, post)
    world.now += 700
    services.monitor.tick()
    body = json.loads(networks.sent[0][3])
    assert body["author"] == "urn:li:person:abc" and body["commentary"] == "Hello \\(all\\)" and body["content"]["media"]["id"] == "urn:li:image:1"
    assert networks.sent[0][4]["linkedin-version"] == "202609"
    assert "LinkedIn does not let apps" in api.post("/v1/social/stats").json()["gaps"][0]
    assert api.get(f"/v1/social/posts/{post['id']}/image").content == JPG


def test_failure_is_reported_and_not_repeated(world, services, api, networks):
    connect(api, "facebook"), connect(api, "linkedin")
    post = draft(api, world, ["facebook:77", "linkedin:urn:li:person:abc"])
    approve(api, post)
    networks.fail = {"linkedin"}
    world.now += 700
    services.monitor.tick()
    networks.fail = set()
    services.monitor.tick()
    assert [s[0] for s in networks.sent] == ["facebook"]
    assert api.get("/v1/social").json()["posts"][0]["status"] == "PARTLY"
    assert [n["title"] for n in api.get("/v1/notifications").json() if n["kind"] == "marketing"] == ["A post could not be published"]
    assert api.post("/v1/social/stats").json()["gaps"] == []
    assert api.get("/v1/social").json()["posts"][0]["stats"]["facebook:77"]["likes"] == 9


def test_late_posts_expired_access_and_disconnecting(world, services, api, networks):
    connect(api, "facebook"), connect(api, "linkedin")
    late = draft(api, world, ["facebook:77"])
    approve(api, late)
    world.now += 2 * 86400
    services.monitor.tick()
    assert networks.sent == []  # the server was away too long, so a person decides again
    world.now += 61 * 86400
    assert "access ends" in draft(api, world, ["linkedin:urn:li:person:abc"])["problems"][0]
    fresh = draft(api, world, ["facebook:77"])
    approve(api, fresh)
    assert api.delete("/v1/social/accounts/facebook:77").status_code == 204
    assert api.get("/v1/social").json()["posts"][0]["status"] == "DRAFT"


def test_withdraw_delete_and_only_jpg(world, api, networks):
    connect(api, "facebook")
    post = draft(api, world, ["facebook:77"])
    approve(api, post)
    assert api.post(f"/v1/social/posts/{post['id']}/withdraw").json()["status"] == "DRAFT"
    assert api.post(f"/v1/social/posts/{post['id']}/by-hand").json()["status"] == "BY_HAND"
    assert api.delete(f"/v1/social/posts/{post['id']}").status_code == 204
    assert api.put("/v1/social/posts", json={"text": "x", "publish_at": 1, "image": base64.b64encode(b"<svg>").decode()}).status_code == 409


def test_networks_without_an_app_explain_the_setup(api):
    assert api.get("/v1/social").json()["ready"] == {"facebook": False, "instagram": False, "linkedin": False}
    assert "SOCIAL_SETUP" in api.post("/v1/social/connect/linkedin").json()["detail"]


def test_two_schedulers_and_a_late_stop_cannot_send_twice(world, services, api, networks):
    connect(api, "facebook")
    post = draft(api, world, ["facebook:77"])
    approve(api, post)
    world.now += 700
    social = services.social
    seen = social.posts()  # what both schedulers read at the same moment
    social.posts = lambda: seen
    social.run()
    social.run()
    del social.posts
    assert len(networks.sent) == 1
    second = draft(api, world, ["facebook:77"], publish_at=world.now)
    approve(api, second)
    seen = social.posts()
    api.post(f"/v1/social/posts/{second['id']}/withdraw")
    social.posts = lambda: seen
    social.run()  # read the post before the owner stopped it
    del social.posts
    assert len(networks.sent) == 1
    assert api.post(f"/v1/social/posts/{post['id']}/by-hand").status_code == 409


def test_drafts_of_the_first_version_are_kept(world, services, api, networks):
    connect(api, "facebook")
    post = draft(api, world, ["facebook:77"])
    services.db.set_setting("social_posts", [services.db.setting(f"social_post:{post['id']}")])
    services.db.execute("DELETE FROM settings WHERE key = ?", f"social_post:{post['id']}")
    assert api.get("/v1/social").json()["posts"] == []
    services.social._carry_over()
    services.social._carry_over()
    assert [p["text"] for p in api.get("/v1/social").json()["posts"]] == ["Hello (all)"]
    assert services.db.setting("social_posts") is None
    assert approve(api, post).status_code == 200
