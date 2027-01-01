# Site Pulse — Visual Website Inspector

Runs a Chromium browser in an isolated context, captures a screenshot, and applies deterministic checks: blank screens, required text, homepage status, console errors and failed requests. No generative AI is used for the verdict.

## Run tests
    pip install -r requirements.txt
    pytest -q

## Run the service
    export INSPECTOR_TOKEN=<long random value>
    export INSPECTOR_ALLOWED_HOSTS=am-one-topaz.vercel.app
    uvicorn inspector.api:app --port 8080

Then call `POST /inspect` with `Authorization: Bearer <token>` and a JSON body such as:

    {"url": "https://am-one-topaz.vercel.app/", "profile": "oneplus7", "required_text": ["Menu"]}

Results are `PASS`, `FAIL` or `INCOMPLETE`. `INCOMPLETE` means monitoring could not finish. It does not mean the website is down.

## Safety
- HTTPS only, and only hosts listed in `INSPECTOR_ALLOWED_HOSTS`.
- Private, loopback and local-network addresses are refused, including redirects and sub-requests.
- Screenshots are not stored by this service. Only a SHA-256 hash is returned unless the caller asks for the image.
- URLs in findings have query strings removed.

- E-mail addresses, phone and card numbers, typed values and `data-private` elements are masked in the page before the screenshot is taken.
- Only one browser runs at a time, because the current server has 1 GB of memory.

## Screenshot API (new in this branch, not yet deployed)
The container also serves `POST /api/inspect`, with the same token and allowlist as `/mcp`. Send `"include_screenshot": true` to
receive the masked PNG. The Site Pulse backend stores it, compares it with the approved baseline and serves it to paired phones.
Until the server runs this version, the backend falls back to the MCP tool, which returns a hash and no image.

### Updating the live server
On the server:

    curl -fsSLO https://raw.githubusercontent.com/Premkumar8/SitePulse/feature/milestones-core/visual-inspector/update-server.sh
    sudo bash update-server.sh            # checks only, changes nothing
    sudo bash update-server.sh --apply    # updates

The script replaces only the inspector's Python files and restarts only the inspector. It keeps changes made on the server, makes a backup,
and goes back by itself if the connector, the restaurant's menu or the screenshots do not work afterwards. It does not touch Caddy.

### Adding a website
Add its host name to `INSPECTOR_ALLOWED_HOSTS` on the server and restart the container. The allowlist cannot be changed remotely.

## Not yet done
- DNS-level protection against rebinding to private addresses; the network should also block private ranges.

## MCP connector for Claude (Oracle VM)
The container serves an MCP connector at `/mcp` on port 8080. Claude calls it from Anthropic's cloud, so it must be reachable on the public internet over HTTPS with a domain name.

Tools:
- `inspect_website(url, profile, required_text)`: returns `PASS`, `FAIL` or `INCOMPLETE` and findings. It never returns page content.
- `inspector_status()`: lists allowlist names and viewport profiles.

Setup on the VM:
1. Set `INSPECTOR_TOKEN` and `INSPECTOR_ALLOWED_HOSTS` in the container environment. Do not put them in the repository.
2. Point a domain (or a free DuckDNS name) at the VM's public IP.
3. Put Caddy in front, for example with `reverse_proxy localhost:8080` and your domain as the site address. Caddy obtains the HTTPS certificate.
4. In claude.ai, add a custom connector with `https://<your-domain>/mcp`, and send the token as the bearer credential.

Only connect this to Claude after you've checked the allowlist and the token.
