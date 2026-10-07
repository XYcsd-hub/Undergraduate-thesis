"""Local fixed-upstream HTTP adapter for AMap; credentials never leave the backend."""
import ipaddress
import json
import re
from urllib.parse import urlsplit
import httpx
from fastapi import APIRouter, Request
from fastapi.responses import JSONResponse, Response
from integrations.maps.settings import read_map_settings
from integrations.maps.privacy import _secret_context, _scrub_text

router = APIRouter()

_path_pattern = re.compile(r"[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*/?\Z")

_query_name_pattern = re.compile(r"[A-Za-z_][A-Za-z0-9_.-]{0,63}\Z")

_callback_pattern = re.compile(r"[A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z_$][A-Za-z0-9_$]*){0,8}\Z")

_sensitive_fields = {"jscode", "securityjscode", "securitycode", "security_code", "amap_security_code", "undergraduate_amap_security_code"}

_unsafe_callback_names = {"__proto__", "prototype", "constructor", "eval", "Function", "setTimeout", "setInterval"}

_safe_headers = {"Cache-Control": "no-store", "X-Content-Type-Options": "nosniff", "Referrer-Policy": "no-referrer"}

MAX_RESPONSE_BYTES = 8 * 1024 * 1024

@router.get("/map/config")
def map_configuration():
    settings = read_map_settings()
    configured = bool(settings.key)
    secure = bool(settings.security_code)
    mode = "proxy" if configured and secure else "direct" if configured else "unconfigured"
    info = {"proxy": "地图使用本机安全代理", "direct": "地图使用公开 Key 直连模式；安全代理尚未配置", "unconfigured": "地图 JS API Key 尚未配置"}[mode]
    return JSONResponse({"configured": configured, "key": settings.key, "serviceHost": "/_AMapService" if configured and secure else "", "securityConfigured": secure, "mode": mode, "info": info}, headers=_safe_headers)

def _failure(status, message, callback=None):
    payload = {"success": False, "message": message, "data": None}
    if callback:
        return Response(callback + "(" + json.dumps(payload, ensure_ascii=True) + ");", status_code=status, media_type="application/javascript", headers=_safe_headers)
    return JSONResponse(payload, status_code=status, headers=_safe_headers)

def _loopback(value):
    if value == "localhost":
        return True
    try:
        address = ipaddress.ip_address(value or "")
        return address.is_loopback or bool(getattr(address, "ipv4_mapped", None) and address.ipv4_mapped.is_loopback)
    except ValueError:
        return False

def _local_request(request):
    if not request.client or not _loopback(request.client.host) or not _loopback(request.url.hostname):
        return False
    if request.headers.get("sec-fetch-site", "").strip().lower() == "cross-site":
        return False
    for name in ("origin", "referer"):
        value = request.headers.get(name)
        if value:
            try:
                parsed = urlsplit(value)
                trusted = parsed.scheme in ("http", "https") and not parsed.username and not parsed.password and _loopback(parsed.hostname)
            except ValueError:
                trusted = False
            if not trusted:
                return False
    return True

def _callback(parameters):
    values = [value for name, value in parameters if name.lower() in {"callback", "cb", "jsonp"}]
    if not values:
        return None
    if len(values) != 1 or len(values[0]) > 128 or not _callback_pattern.fullmatch(values[0]) or any(name in _unsafe_callback_names for name in values[0].split(".")):
        raise ValueError("invalid callback")
    return values[0]

def _sanitize_data(value, private_values):
    if isinstance(value, dict):
        return {_scrub_text(key, private_values): _sanitize_data(item, private_values) for key, item in value.items() if key.lower() not in _sensitive_fields}
    if isinstance(value, list):
        return [_sanitize_data(item, private_values) for item in value]
    if isinstance(value, str):
        return _scrub_text(value, private_values)
    if str(value) in private_values:
        return "[redacted]"
    return value

def _public_response(upstream, callback, settings):
    content = upstream.content
    if not 200 <= upstream.status_code < 300:
        return _failure(502, "地图上游服务返回错误，请检查地图配置或稍后重试", callback)
    mime = upstream.headers.get("content-type", "application/json").split(";", 1)[0].strip().lower()
    if mime in {"image/png", "image/jpeg", "image/webp", "image/gif", "application/octet-stream", "application/x-protobuf", "application/vnd.google.protobuf"}:
        if callback or settings.security_code.encode() in content:
            return _failure(502, "地图上游返回了不安全内容", callback)
        return Response(content, media_type=mime, headers=_safe_headers)
    if mime not in {"application/json", "text/json", "text/plain", "text/html", "application/javascript", "text/javascript", "application/x-javascript"}:
        return _failure(502, "地图上游返回格式不受支持", callback)
    try:
        text = content.decode("utf-8-sig")
        if callback and text.strip().startswith(callback + "("):
            expression = text.strip()
            if expression.endswith(";"):
                expression = expression[:-1].rstrip()
            if not expression.endswith(")"):
                raise ValueError()
            text = expression[len(callback) + 1:-1]
        def invalid_constant(value):
            raise ValueError("non-finite JSON number")
        data = json.loads(text, parse_constant=invalid_constant)
        if not isinstance(data, (dict, list)):
            raise ValueError()
        data = _sanitize_data(data, (settings.security_code,))
    except (ValueError, UnicodeError, RecursionError):
        return _failure(502, "地图上游返回格式不受支持", callback)
    if callback:
        return Response(callback + "(" + json.dumps(data, ensure_ascii=True, allow_nan=False) + ");", media_type="application/javascript", headers=_safe_headers)
    return JSONResponse(data, headers=_safe_headers)

def _client():
    return httpx.AsyncClient(timeout=httpx.Timeout(8, connect=3), follow_redirects=False, trust_env=False)

@router.get("/_AMapService/{path:path}")
async def amap_service(path: str, request: Request):
    if not _local_request(request):
        return _failure(403, "地图代理仅供本机同源页面使用")
    if not path or len(path) > 256 or not _path_pattern.fullmatch(path) or "%" in request.scope.get("raw_path", b"").decode("ascii", errors="replace"):
        return _failure(400, "地图代理请求路径无效")
    parameters = list(request.query_params.multi_items())
    if len(request.scope.get("query_string", b"")) > 8192 or len(parameters) > 64:
        return _failure(400, "地图代理请求参数过长")
    if any(not _query_name_pattern.fullmatch(name) for name, _ in parameters):
        return _failure(400, "地图代理请求参数名称无效")
    try:
        callback = _callback(parameters)
    except ValueError:
        return _failure(400, "地图回调名称无效")
    settings = read_map_settings()
    if callback and settings.security_code and settings.security_code.casefold() in callback.casefold():
        return _failure(400, "地图回调名称无效")
    if any(name.lower() in _sensitive_fields for name, _ in parameters):
        return _failure(400, "安全参数由服务器配置，客户端不能指定", callback)
    if not settings.key:
        return _failure(503, "地图 JS API Key 尚未配置", callback)
    if not settings.security_code:
        return _failure(503, "地图安全代理缺少安全码；请配置本机地图安全码或使用可用的公开 Key 直连模式", callback)
    keys = [value for name, value in parameters if name.lower() == "key"]
    if len(keys) > 1 or (keys and keys[0] != settings.key):
        return _failure(400, "地图请求 Key 与本机配置不匹配", callback)
    parameters = [(name, value) for name, value in parameters if name.lower() != "key"]
    parameters += [("key", settings.key), ("jscode", settings.security_code)]
    host = "webapi.amap.com" if path == "v4/map/styles" or path.startswith("v4/map/styles/") else "restapi.amap.com"
    headers = {"Accept": "*/*", "User-Agent": "CampusEV-LocalMap/1.0"}
    referer = request.headers.get("referer") or request.headers.get("origin")
    if referer:
        origin = urlsplit(referer)
        headers["Referer"] = f"{origin.scheme}://{origin.netloc}/"
    context = _secret_context.set((settings.security_code,))
    try:
        async with _client() as client:
            async with client.stream("GET", "https://" + host + "/" + path, params=parameters, headers=headers) as upstream:
                chunks = []
                size = 0
                async for chunk in upstream.aiter_bytes():
                    size += len(chunk)
                    if size > MAX_RESPONSE_BYTES:
                        return _failure(502, "地图上游响应过大", callback)
                    chunks.append(chunk)
                # aiter_bytes already decompresses transport encodings. Do not
                # copy Content-Encoding/Length or any private upstream headers.
                buffered = httpx.Response(upstream.status_code, headers={"content-type": upstream.headers.get("content-type", "application/json")}, content=b"".join(chunks))
                return _public_response(buffered, callback, settings)
    except httpx.TimeoutException:
        return _failure(504, "地图代理请求超时，请稍后重试", callback)
    except Exception:
        # Never expose upstream URLs (which include jscode), headers or exceptions.
        return _failure(502, "地图代理连接失败，请稍后重试", callback)
    finally:
        _secret_context.reset(context)
