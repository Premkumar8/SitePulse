"""The Vercel entry point, started as its own process like on the platform."""

import os
import subprocess
import sys

import pytest

from sitepulse.db import clean_url

CODE = """
from fastapi.testclient import TestClient
from app import app
c = TestClient(app)
print(c.get("/health").status_code, c.get("/internal/tick").status_code, c.get("/v1/status").status_code)
"""


def start(database):
    env = {k: v for k, v in os.environ.items() if k not in ("DATABASE_URL", "POSTGRES_URL", "SITEPULSE_DB", "CRON_SECRET")}
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    run = subprocess.run([sys.executable, "-W", "ignore", "-c", CODE], env=env | {"DATABASE_URL": database}, cwd=root, capture_output=True, text=True)
    assert run.returncode == 0, run.stderr
    return run.stdout.split()


def test_without_a_database_it_explains_itself():
    assert start("") == ["503", "503", "503"]


@pytest.mark.skipif(not os.environ.get("TEST_POSTGRES"), reason="needs PostgreSQL")
def test_with_a_database_it_runs():
    url = os.environ["TEST_POSTGRES"] + "?supa=base-pooler.x"
    assert start(url) == ["200", "200", "401"]


def test_provider_options_are_removed():
    assert clean_url("postgres://u:p%40@h:6543/db?sslmode=require&supa=x&pgbouncer=true") == "postgres://u:p%40@h:6543/db?sslmode=require"
