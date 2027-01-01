"""Server entry point: uvicorn sitepulse.main:app. Run one process only, because it owns the scheduler."""

import logging

from .api import Services, create_app
from .config import Config

logging.basicConfig(level=logging.INFO)
app = create_app(Services(Config()))
