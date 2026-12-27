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
