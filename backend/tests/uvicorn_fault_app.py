"""Subprocess-only wrapper with injected faults; never imported by production."""
import argparse
import os
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

def build_test_app(control=False):
    from alembic import command
    from sqlalchemy.engine import make_url
    from db import engine
    from init_db import migration_config
    if make_url(os.environ["TEST_DATABASE_URL"]).get_backend_name() != "sqlite":
        raise RuntimeError("The log regression wrapper only accepts isolated SQLite")
    config = migration_config()
    with engine.connect() as connection:
        config.attributes["connection"] = connection
        command.upgrade(config, "head")
        connection.commit()
    from fastapi import FastAPI, HTTPException
    from starlette.background import BackgroundTask
    from starlette.responses import JSONResponse, StreamingResponse
    from sqlalchemy.exc import IntegrityError, StatementError
    from app import app as production_app
    from web.lifecycle import lifespan
    # The control reconstructs the previous handler-only design and supplies
    # real-server evidence that Starlette re-raises after a sanitized response.
    application = FastAPI(lifespan=lifespan, exception_handlers=production_app.exception_handlers) if control else production_app

    def secret_fault():
        raise RuntimeError(os.environ["THESIS_LOG_TEST_SENTINEL"])

    @application.get("/__tests__/health")
    def health():
        return {"ready": True}

    @application.get("/__tests__/runtime-fault")
    def runtime_fault():
        secret_fault()

    @application.get("/__tests__/sql-fault")
    def sql_fault():
        secret = os.environ["THESIS_LOG_TEST_SENTINEL"]
        raise StatementError("unhandled SQL failure", "SELECT :secret", {"secret": secret}, ValueError(secret))

    @application.get("/__tests__/http-error")
    def http_error():
        raise HTTPException(status_code=403, detail="无权执行此操作")

    @application.get("/__tests__/conflict-error")
    def conflict_error():
        secret = os.environ["THESIS_LOG_TEST_SENTINEL"]
        raise IntegrityError("INSERT synthetic", {"secret": secret}, ValueError(secret))

    @application.get("/__tests__/validation")
    def validation(count: int):
        return {"count": count}

    @application.get("/__tests__/background-fault")
    def background_fault():
        return JSONResponse({"ready": True}, background=BackgroundTask(secret_fault))

    @application.get("/__tests__/stream-fault")
    def stream_fault():
        async def stream():
            yield b"partial"
            secret_fault()
        return StreamingResponse(stream(), media_type="text/plain")

    return application

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, required=True)
    parser.add_argument("--control", action="store_true")
    args = parser.parse_args()
    application = build_test_app(control=args.control)
    import uvicorn
    uvicorn.run(application, host="127.0.0.1", port=args.port, access_log=False, log_level="info")
