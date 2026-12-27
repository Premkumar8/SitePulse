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

## Not yet done
- DNS-level protection against rebinding to private addresses; the network should also block private ranges.
- Baseline storage and comparison API (the analysis functions exist and are tested).
- Persistent screenshot history with retention.
- Scheduling. The Docker image runs the API only; the backend in Milestone 4 will schedule calls.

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
