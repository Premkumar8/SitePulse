"""Entry point on Vercel. Its scheduler calls /internal/tick, so no thread is started here."""

from fastapi import FastAPI
from fastapi.responses import JSONResponse

from sitepulse.api import Services, create_app
from sitepulse.config import Config

config = Config()
if config.database.startswith(("postgres://", "postgresql://")):
    app = create_app(Services(config, early_seconds=600), run_scheduler=False)
else:
    app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)

    @app.api_route("/{path:path}", methods=["GET", "POST", "PUT", "DELETE"])
    def not_ready(path: str) -> JSONResponse:
        return JSONResponse({"detail": "Connect a database to this Vercel project, then redeploy it"}, status_code=503)
