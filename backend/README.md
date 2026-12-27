# Site Pulse backend

Checks the websites when the phone is off, keeps screenshots and incidents, runs the approved recovery workflow and queues
notifications. FastAPI and SQLite in one small process, limited to 256 MB of memory.

## Run the tests
    pip install -r requirements.txt -r requirements-dev.txt
    python -m pytest -q

## Deploy
Any small server with Docker and an HTTPS address works. Keep it away from the restaurant's server if you can: a monitor on the same
machine goes down together with what it monitors.

1. Copy this folder to the server, then `cp .env.example .env` and fill in the values there.
2. `docker compose up -d --build`
3. Put an HTTPS proxy in front of `127.0.0.1:8090`. For Caddy, add a new site block and leave the existing ones as they are:

       backend.example.com {
           reverse_proxy 127.0.0.1:8090
       }

4. Create a pairing code: `docker compose exec backend python -m sitepulse.pair`
5. In the app, open More > Cloud backend, and enter the address and the code. The code works once, for 10 minutes.

Point a free outside uptime monitor at `/health`. It fails when the server or the scheduler stops.

## Backup and rollback
- Backup: `docker compose exec backend python -c "import sqlite3; sqlite3.connect('/data/sitepulse.db').execute(\"VACUUM INTO '/data/backup.db'\")"`
- Rollback: check out the previous version and run `docker compose up -d --build`. Migrations only add to the database.

## Recovery
Recovery is off for every website until you set it. The levels are 0 (monitor only), 1 (ask for approval) and 2 (automatic).

The only action is starting the workflow named in the website's settings. It starts only when all of these are true:
- the homepage loads and every configured API fails with a server error, in at least two checks
- Supabase confirms that exactly this project (reference and name) is paused, or you approve it yourself
- no attempt was made for this incident, in the last 6 hours, or twice in the last 24 hours
- the workflow is not already running, and the emergency stop is off

Success is reported only after the APIs and the visual inspection pass.

## Security
- Phones get their own token by pairing. Only its hash is stored, and each phone can be removed.
- Monitored addresses must be public HTTPS. Every redirect is checked again. The address is resolved separately from the connection, so
  a hostile DNS server could still change its answer in between. Add only websites you trust.
- Provider tokens stay on the server. They are never sent to the app or written to logs.
