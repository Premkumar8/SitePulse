"""SQLite storage with ordered migrations. Every write is a short transaction."""

import json
import sqlite3
import threading
from contextlib import contextmanager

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
    """,
]


class Database:
    def __init__(self, path: str):
        self._conn = sqlite3.connect(path, check_same_thread=False, isolation_level=None)
        self._conn.row_factory = sqlite3.Row
        self._lock = threading.RLock()
        self._conn.execute("PRAGMA foreign_keys = ON")
        self._conn.execute("PRAGMA journal_mode = WAL")
        self._migrate()

    def _migrate(self) -> None:
        version = self._conn.execute("PRAGMA user_version").fetchone()[0]
        for number, script in enumerate(MIGRATIONS[version:], start=version + 1):
            self._conn.executescript(f"BEGIN; {script} PRAGMA user_version = {number}; COMMIT;")

    @contextmanager
    def transaction(self):
        with self._lock:
            if self._conn.in_transaction:
                yield
                return
            self._conn.execute("BEGIN IMMEDIATE")
            try:
                yield
                self._conn.execute("COMMIT")
            except BaseException:
                self._conn.execute("ROLLBACK")
                raise

    def execute(self, sql: str, *args) -> sqlite3.Cursor:
        with self._lock:
            return self._conn.execute(sql, args)

    def all(self, sql: str, *args) -> list[dict]:
        with self._lock:
            return [dict(r) for r in self._conn.execute(sql, args).fetchall()]

    def one(self, sql: str, *args) -> dict | None:
        with self._lock:
            row = self._conn.execute(sql, args).fetchone()
        return dict(row) if row else None

    def setting(self, key: str, default=None):
        row = self.one("SELECT value FROM settings WHERE key = ?", key)
        return json.loads(row["value"]) if row else default

    def set_setting(self, key: str, value) -> None:
        self.execute("INSERT INTO settings VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value", key, json.dumps(value))

    def audit(self, at: float, actor: str, action: str, detail: str = "") -> None:
        self.execute("INSERT INTO audit (at, actor, action, detail) VALUES (?, ?, ?, ?)", at, actor, action, detail)

    def close(self) -> None:
        with self._lock:
            self._conn.close()
