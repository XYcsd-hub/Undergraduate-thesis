"""Uvicorn entrypoint; composition lives in application.factory."""
from application.factory import create_app

app = create_app()
