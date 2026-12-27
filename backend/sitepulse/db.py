"""Storage in SQLite (one server) or PostgreSQL (Vercel), with ordered migrations.

The SQL is written once, in the SQLite dialect. `_postgres` translates the few differences, and the
test suite runs against both databases.
"""

import json
import re
import sqlite3
import threading
import time
from contextlib import contextmanager
from urllib.parse import parse_qsl, urlencode, urlsplit, urlunsplit

# Append only. Never edit a migration that has shipped.
MIGRATIONS = [
    """
    CREATE TABLE sites (
        id INTEGER PRIMARY KEY, url TEXT NOT NULL UNIQUE, name TEXT NOT NULL,
        profile TEXT NOT NULL DEFAULT '{}', recovery TEXT NOT NULL DEFAULT '{}',
        interval_minutes INTEGER NOT NULL DEFAULT 15, next_check_at REAL NOT NULL DEFAULT 0,
        visual_hours INTEGER NOT NULL DEFAULT 6, next_visual_at REAL NOT NULL DEFAULT 0,
        maintenance_until REAL NOT NULL DEFAULT 0, state TEXT NOT NULL DEFAULT 'UNKNOWN', report TEXT);
    CREATE TABLE checks (
        id INTEGER PRIMARY KEY, site_id INTEGER NOT NULL REFERENCES sites(id) ON DELETE CASCADE,
        at REAL NOT NULL, state TEXT NOT NULL, ok INTEGER NOT NULL, response_ms INTEGER, score INTEGER);
    CREATE INDEX checks_site ON checks(site_id, at);
    CREATE TABLE incidents (
        id INTEGER PRIMARY KEY, site_id INTEGER NOT NULL REFERENCES sites(id) ON DELETE CASCADE,
        title TEXT NOT NULL, severity TEXT NOT NULL, status TEXT NOT NULL, opened_at REAL NOT NULL,
        resolved_at REAL, failed_checks INTEGER NOT NULL DEFAULT 1, report TEXT, timeline TEXT NOT NULL DEFAULT '[]');
    CREATE UNIQUE INDEX one_active_incident ON incidents(site_id) WHERE status != 'RESOLVED';
    CREATE TABLE inspections (
        id INTEGER PRIMARY KEY, site_id INTEGER NOT NULL REFERENCES sites(id) ON DELETE CASCADE,
        at REAL NOT NULL, profile TEXT NOT NULL, reason TEXT NOT NULL, state TEXT NOT NULL,
        findings TEXT NOT NULL, sha256 TEXT, image TEXT, diff_image TEXT, changed REAL);
    CREATE INDEX inspections_site ON inspections(site_id, profile, at);
    CREATE TABLE baselines (
        site_id INTEGER NOT NULL REFERENCES sites(id) ON DELETE CASCADE, profile TEXT NOT NULL,
        inspection_id INTEGER NOT NULL, image TEXT NOT NULL, approved_at REAL NOT NULL, PRIMARY KEY (site_id, profile));
    CREATE TABLE recoveries (
        id INTEGER PRIMARY KEY, site_id INTEGER NOT NULL REFERENCES sites(id) ON DELETE CASCADE,
        incident_id INTEGER NOT NULL, status TEXT NOT NULL, reason TEXT NOT NULL, created_at REAL NOT NULL,
        started_at REAL, finished_at REAL, run_id INTEGER, detail TEXT NOT NULL DEFAULT '');
    CREATE UNIQUE INDEX one_active_recovery ON recoveries(site_id)
        WHERE status IN ('PENDING_APPROVAL', 'STARTING', 'RUNNING', 'VERIFYING');
    CREATE UNIQUE INDEX one_recovery_per_incident ON recoveries(incident_id);
    CREATE TABLE devices (
        id INTEGER PRIMARY KEY, name TEXT NOT NULL, token_hash TEXT NOT NULL UNIQUE,
        created_at REAL NOT NULL, last_seen_at REAL, push_token TEXT);
    CREATE TABLE pairing_codes (code_hash TEXT PRIMARY KEY, expires_at REAL NOT NULL);
    CREATE TABLE notifications (
        id INTEGER PRIMARY KEY, at REAL NOT NULL, kind TEXT NOT NULL, severity TEXT NOT NULL,
        title TEXT NOT NULL, body TEXT NOT NULL, link TEXT NOT NULL DEFAULT '', dedupe TEXT NOT NULL,
        push_status TEXT NOT NULL DEFAULT 'QUEUED', attempts INTEGER NOT NULL DEFAULT 0);
    CREATE INDEX notifications_dedupe ON notifications(dedupe, at);
    CREATE TABLE audit (id INTEGER PRIMARY KEY, at REAL NOT NULL, actor TEXT NOT NULL, action TEXT NOT NULL, detail TEXT NOT NULL);
    CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);
    CREATE TABLE files (name TEXT PRIMARY KEY, data BLOB NOT NULL);
    """,
]


SCHEMA = "sitepulse"
TABLES = "|".join(re.findall(r"CREATE TABLE (\w+)", "".join(MIGRATIONS)))
_TABLE_USE = re.compile(rf"\b(FROM|INTO|UPDATE|JOIN|TABLE|REFERENCES|ON)(\s+)({TABLES})\b")
IDLE_SECONDS = 20


def clean_url(url: str) -> str:
    """Drops options that hosting providers add for their own tools and PostgreSQL does not know."""
    parts = urlsplit(url)
    query = [(k, v) for k, v in parse_qsl(parts.query) if k not in ("supa", "pgbouncer", "workaround")]
    return urlunsplit(parts._replace(query=urlencode(query)))


def _postgres(sql: str) -> str:
    """Own schema: on Supabase, tables in "public" can be reachable through its web API."""
    return _TABLE_USE.sub(rf"\1\2{SCHEMA}.\3", sql).replace("%", "%%").replace("?", "%s").replace("LIMIT -1 ", "")


def _postgres_ddl(sql: str) -> str:
    sql = sql.replace("INTEGER PRIMARY KEY", "BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY")
    return _TABLE_USE.sub(rf"\1\2{SCHEMA}.\3", sql.replace(" REAL", " DOUBLE PRECISION").replace(" BLOB", " BYTEA"))


class Database:
    def __init__(self, target: str):
        """target is a file path, or a postgres:// address."""
        self._target = target
        self.is_postgres = target.startswith(("postgres://", "postgresql://"))
        self._lock = threading.RLock()
        self._in_transaction = False
        self._used = 0.0
        self._conn = self._connect()
        self._migrate()

    def _connect(self):
        if self.is_postgres:
            import psycopg
            from psycopg.rows import dict_row

            # Prepared statements do not work through the connection poolers that serverless hosting needs.
            return psycopg.connect(clean_url(self._target), autocommit=True, row_factory=dict_row, prepare_threshold=None, connect_timeout=10)
        conn = sqlite3.connect(self._target, check_same_thread=False, isolation_level=None)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA foreign_keys = ON")
        conn.execute("PRAGMA journal_mode = WAL")
        return conn

    def _run(self, sql: str, args: tuple = ()):
        if not self.is_postgres:
            return self._conn.execute(sql, args)
        # A paused function wakes up with a connection that the server closed long ago.
        if not self._in_transaction and time.monotonic() - self._used > IDLE_SECONDS:
            import psycopg
            try:
                self._conn.execute("SELECT 1")
            except psycopg.OperationalError:
                self._conn = self._connect()
        self._used = time.monotonic()
        return self._conn.execute(_postgres(sql), args)

    def _migrate(self) -> None:
        if not self.is_postgres:
            version = self._conn.execute("PRAGMA user_version").fetchone()[0]
            for number, script in enumerate(MIGRATIONS[version:], start=version + 1):
                self._conn.executescript(f"BEGIN; {script} PRAGMA user_version = {number}; COMMIT;")
            return
        with self._conn.transaction():
            # Several functions can start at the same moment. Only one of them migrates.
            self._conn.execute("SELECT pg_advisory_xact_lock(727274)")
            self._conn.execute(f"CREATE SCHEMA IF NOT EXISTS {SCHEMA}")
            self._conn.execute(f"CREATE TABLE IF NOT EXISTS {SCHEMA}.schema_version (version INTEGER NOT NULL)")
            row = self._conn.execute(f"SELECT MAX(version) AS v FROM {SCHEMA}.schema_version").fetchone()
            for number, script in enumerate(MIGRATIONS[row["v"] or 0:], start=(row["v"] or 0) + 1):
                self._conn.execute(_postgres_ddl(script))
                self._conn.execute(f"INSERT INTO {SCHEMA}.schema_version VALUES ({number})")

    @contextmanager
    def transaction(self):
        with self._lock:
            if self._in_transaction:
                yield
                return
            self._run("BEGIN" if self.is_postgres else "BEGIN IMMEDIATE")
            self._in_transaction = True
            try:
                yield
                self._run("COMMIT")
            except BaseException:
                self._run("ROLLBACK")
                raise
            finally:
                self._in_transaction = False

    def execute(self, sql: str, *args) -> int:
        """Runs a write and returns the number of changed rows."""
        with self._lock:
            return self._run(sql, args).rowcount

    def insert(self, sql: str, *args) -> int:
        """Runs an INSERT and returns the new id."""
        with self._lock:
            return self._run(sql + " RETURNING id", args).fetchone()["id"]

    def all(self, sql: str, *args) -> list[dict]:
        with self._lock:
            return [dict(r) for r in self._run(sql, args).fetchall()]

    def one(self, sql: str, *args) -> dict | None:
        with self._lock:
            row = self._run(sql, args).fetchone()
        return dict(row) if row else None

    def claim(self, name: str, now: float, seconds: float) -> bool:
        """True for exactly one caller until the time is over, also across several server instances."""
        self.execute("INSERT INTO settings (key, value) VALUES (?, '0') ON CONFLICT(key) DO NOTHING", f"claim:{name}")
        return self.execute("UPDATE settings SET value = ? WHERE key = ? AND CAST(value AS DOUBLE PRECISION) <= ?",
                            str(now + seconds), f"claim:{name}", now) == 1

    def release(self, name: str) -> None:
        self.execute("UPDATE settings SET value = '0' WHERE key = ?", f"claim:{name}")

    def setting(self, key: str, default=None):
        row = self.one("SELECT value FROM settings WHERE key = ?", key)
        return json.loads(row["value"]) if row else default

    def set_setting(self, key: str, value) -> None:
        self.execute("INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value", key, json.dumps(value))

    def audit(self, at: float, actor: str, action: str, detail: str = "") -> None:
        self.execute("INSERT INTO audit (at, actor, action, detail) VALUES (?, ?, ?, ?)", at, actor, action, detail)

    def close(self) -> None:
        with self._lock:
            self._conn.close()
