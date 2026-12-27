# Site Pulse backend

Checks the websites when the phone is off, keeps screenshots and incidents, runs the approved recovery workflow and queues
notifications. FastAPI with PostgreSQL on Vercel, or with SQLite in one small process on a server.

## Run the tests
    pip install -r requirements.txt -r requirements-dev.txt
    python -m pytest -q

## Deploy on Vercel (free plan)
The Vercel project uses this folder as its root directory. `vercel.json` makes Vercel call `/internal/tick` every 15 minutes, which is the
shortest interval on the free plan. Vercel may shift each call by up to 15 minutes, so an outage is noticed within about 30 minutes.

The deployed project contains only `app.py`, `vercel.json` and a `requirements.txt` that installs this folder from one exact commit on
GitHub. After connecting GitHub to the Vercel account, link this repository with `backend` as the root directory instead.

In the project on vercel.com:
1. **Storage**: create or connect a PostgreSQL database, such as the free Neon plan. Vercel fills in `DATABASE_URL` itself. All tables go
   into their own schema, `sitepulse`.
2. **Settings > Environment Variables**, for Production, marked as sensitive:
   - `PAIRING_KEY`: a password you make up, at least 16 characters. It connects phones. Remove it when all phones are connected.
   - `INSPECTOR_TOKEN`: the visual inspector's token. `INSPECTOR_URL` is its address.
   - `GITHUB_TOKEN` and `SUPABASE_TOKEN`: only for recovery. See `.env.example`.
   - `CRON_SECRET`: optional. Without it anybody can trigger a scheduled run, but a run only does what is due, and only one runs at a time.
3. **Deployments**: redeploy, because new values apply only to new deployments.
4. In the app, open More > Cloud backend. Enter the address and the `PAIRING_KEY` as the pairing code.

## Deploy with Docker instead
Checks can then run every 5 minutes, and nothing else changes. Use another machine than the restaurant's: a monitor on the same machine
goes down together with what it monitors.

1. Copy this folder to the server, then `cp .env.example .env` and fill in the values there.
2. `docker compose up -d --build`
3. Put an HTTPS proxy in front of `127.0.0.1:8090`. For Caddy, add a new site block and leave the existing ones as they are:

       backend.example.com {
           reverse_proxy 127.0.0.1:8090
       }

4. Create a pairing code: `docker compose exec backend python -m sitepulse.pair`. It works once, for 10 minutes.

Point a free outside uptime monitor at `/health`. It fails when the server or the scheduler stops.

## Backup and rollback
- Backup with Docker: `docker compose exec backend python -c "import sqlite3; sqlite3.connect('/data/sitepulse.db').execute(\"VACUUM INTO '/data/backup.db'\")"`
- Rollback on Vercel: promote the previous deployment. With Docker: check out the previous version and run `docker compose up -d --build`. Migrations only add to the database.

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
