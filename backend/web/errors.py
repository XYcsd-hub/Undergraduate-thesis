import logging
import secrets
import traceback
from fastapi import Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from sqlalchemy.exc import IntegrityError
from starlette.exceptions import HTTPException as StarletteHTTPException
from core.errors import BusinessError
from web.responses import wrap

logger = logging.getLogger("campus.api")

async def unknown_error(request, exc):
    reference = secrets.token_hex(6)
    # No exception text, local variables, request body or SQL parameters are logged.
    frames = [(f.name, f.lineno) for f in traceback.extract_tb(exc.__traceback__)]
    logger.error("request_failure reference=%s kind=%s frames=%s", reference, type(exc).__name__, frames)
    return JSONResponse(status_code=500, content=wrap(None, "服务暂时不可用，错误编号：" + reference, False))

class SanitizedExceptionMiddleware:
    """Contain unexpected HTTP exceptions before the server's traceback logger.

    Starlette's outer ServerErrorMiddleware re-raises even after a custom 500
    response, so a handler alone cannot protect real Uvicorn stderr output.
    Expected HTTP/validation handlers remain inside this pure ASGI boundary.
    """
    def __init__(self, app, error_handler):
        self.app = app
        self.error_handler = error_handler

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            await self.app(scope, receive, send)
            return
        started = False
        finished = False

        async def observe_send(message):
            nonlocal started, finished
            if message["type"] == "http.response.start":
                started = True
            elif message["type"] == "http.response.body" and not message.get("more_body", False):
                finished = True
            await send(message)

        try:
            await self.app(scope, receive, observe_send)
        except Exception as exc:
            try:
                response = await self.error_handler(Request(scope), exc)
                if not started:
                    await response(scope, receive, send)
                elif not finished:
                    # Headers already sent cannot be replaced. End a failed stream;
                    # retain only sanitized diagnostics and never re-raise its text.
                    await send({"type": "http.response.body", "body": b"", "more_body": False})
            except Exception as send_error:
                # A disconnected client/short stream can fail during error output.
                # Propagating that exception would expose the original __context__.
                try:
                    logger.error("error_response_failure kind=%s", type(send_error).__name__)
                except Exception:
                    pass  # Logging sink failures must not expose either exception.

async def integrity_error(request, exc):
    return JSONResponse(status_code=409, content=wrap(None, "记录重复或仍存在关联，请检查后重试", False))

async def validation_error(request, exc):
    return JSONResponse(status_code=400, content=wrap(None, "请求参数错误", False))

async def http_error(request, exc):
    return JSONResponse(status_code=exc.status_code, content=wrap(None, str(exc.detail), False), headers=exc.headers)

async def business_error(request, exc):
    return JSONResponse(status_code=exc.status_code, content=wrap(None, exc.detail, False))

def configure_error_handling(app):
    for kind, handler in ((Exception, unknown_error), (BusinessError, business_error), (IntegrityError, integrity_error), (RequestValidationError, validation_error), (StarletteHTTPException, http_error)):
        app.add_exception_handler(kind, handler)
    app.add_middleware(SanitizedExceptionMiddleware, error_handler=unknown_error)
