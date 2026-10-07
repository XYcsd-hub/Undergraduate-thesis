from contextvars import ContextVar
import logging
import re
from urllib.parse import unquote

_secret_context = ContextVar("amap_proxy_private_values", default=())

def _scrub_text(text, secrets):
    for value in secrets:
        if value:
            text = re.sub(re.escape(value), "[redacted]", text, flags=re.IGNORECASE)
    text = re.sub(r"(?i)((?:jscode|securityjscode|security_code)\s*[=:]\s*)[^&\s\"'<>),;]+", r"\1[redacted]", text)
    return text

class _PrivateParameterLogFilter(logging.Filter):
    def filter(self, record):
        try:
            if record.name == "uvicorn.access" and isinstance(record.args, tuple) and len(record.args) >= 3:
                path = record.args[2]
                if isinstance(path, str) and unquote(path).startswith(("/_AMapService", "/map/config")):
                    arguments = list(record.args)
                    arguments[2] = path.split("?", 1)[0]
                    record.args = tuple(arguments)
            message = record.getMessage()
            message = re.sub(r"(https?://[^\s\"']*/_AMapService/[^?\s\"']*)\?[^\s\"']*", r"\1?[redacted]", message)
            message = re.sub(r"(https://(?:restapi|webapi)\.amap\.com/[^?\s\"']*)\?[^\s\"']*", r"\1?[redacted]", message)
            private_values = _secret_context.get()
            record.msg = _scrub_text(message, private_values)
            record.args = ()
            if private_values:
                record.exc_info = record.exc_text = record.stack_info = None
        except Exception:
            record.msg = "map_proxy_log_redacted"
            record.args = ()
            record.exc_info = record.exc_text = record.stack_info = None
        return True

_log_filter = _PrivateParameterLogFilter()
for _name in ("uvicorn.access", "httpx", "httpcore", "httpcore.connection", "httpcore.http11", "httpcore.http2", "httpcore.proxy", "httpcore.http_proxy", "httpcore.socks_proxy"):
    logging.getLogger(_name).addFilter(_log_filter)
