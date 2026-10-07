"""AMap protocol/security checks with synthetic credentials and HTTP transport."""
import gzip
import json
import logging

import httpx
import pytest
from fastapi import FastAPI
from fastapi.testclient import TestClient
import integrations.maps.proxy as proxy
import integrations.maps.settings as map_settings

PUBLIC_KEY = "a" * 32
PRIVATE_CODE = "b" * 32
ENVIRONMENT_NAMES = ("UNDERGRADUATE_AMAP_JSAPI_KEY", "UNDERGRADUATE_AMAP_SECURITY_CODE", "AMAP_JSAPI_KEY", "AMAP_SECURITY_CODE")

@pytest.fixture(autouse=True)
def isolated_map_configuration(monkeypatch):
    for name in ENVIRONMENT_NAMES:
        monkeypatch.delenv(name, raising=False)
    # Never read/report the current user's real map configuration in assertions.
    monkeypatch.setattr(map_settings, "_registry_value", lambda name: "")
    def no_network():
        raise RuntimeError("external map transport is disabled in this test")
    monkeypatch.setattr(proxy, "_client", no_network)

@pytest.fixture
def map_client():
    application = FastAPI()
    application.include_router(proxy.router)
    with TestClient(application, base_url="http://localhost", client=("127.0.0.1", 51000)) as client:
        yield client

def configure(monkeypatch, security=True):
    monkeypatch.setenv("UNDERGRADUATE_AMAP_JSAPI_KEY", PUBLIC_KEY)
    if security:
        monkeypatch.setenv("UNDERGRADUATE_AMAP_SECURITY_CODE", PRIVATE_CODE)

def mock_upstream(monkeypatch, handler):
    requests = []
    def capture(request):
        requests.append(request)
        return handler(request)
    monkeypatch.setattr(proxy, "_client", lambda: httpx.AsyncClient(transport=httpx.MockTransport(capture), follow_redirects=False, trust_env=False))
    return requests

def test_public_config_modes_never_expose_security_code(map_client, monkeypatch):
    absent = map_client.get("/map/config")
    assert absent.json()["configured"] is False and absent.json()["key"] == ""
    assert absent.json()["mode"] == "unconfigured"
    configure(monkeypatch, security=False)
    direct = map_client.get("/map/config").json()
    assert direct["configured"] is True and direct["key"] == PUBLIC_KEY
    assert direct["serviceHost"] == "" and direct["mode"] == "direct"
    configure(monkeypatch)
    secure = map_client.get("/map/config")
    assert secure.json()["mode"] == "proxy" and secure.json()["serviceHost"] == "/_AMapService"
    assert secure.json()["securityConfigured"] is True
    assert PRIVATE_CODE not in secure.text
    assert secure.headers["cache-control"] == "no-store"

def test_environment_aliases_override_read_only_registry_fallback(monkeypatch):
    registered = {"UNDERGRADUATE_AMAP_JSAPI_KEY": PUBLIC_KEY, "UNDERGRADUATE_AMAP_SECURITY_CODE": PRIVATE_CODE}
    monkeypatch.setattr(map_settings, "_registry_value", lambda name: registered.get(name, ""))
    assert proxy.read_map_settings().key == PUBLIC_KEY
    assert proxy.read_map_settings().security_code == PRIVATE_CODE
    monkeypatch.setenv("AMAP_JSAPI_KEY", "c" * 32)
    monkeypatch.setenv("AMAP_SECURITY_CODE", "d" * 32)
    assert proxy.read_map_settings().key == "c" * 32
    assert proxy.read_map_settings().security_code == "d" * 32
    monkeypatch.setenv("UNDERGRADUATE_AMAP_JSAPI_KEY", "e" * 32)
    assert proxy.read_map_settings().key == "e" * 32
    assert PRIVATE_CODE not in repr(proxy.read_map_settings())

def test_mistaken_private_code_in_public_key_setting_is_not_published(map_client, monkeypatch):
    monkeypatch.setenv("UNDERGRADUATE_AMAP_JSAPI_KEY", PRIVATE_CODE.upper())
    monkeypatch.setenv("UNDERGRADUATE_AMAP_SECURITY_CODE", PRIVATE_CODE)
    response = map_client.get("/map/config")
    assert response.json()["configured"] is False and response.json()["key"] == ""
    assert PRIVATE_CODE not in response.text and PRIVATE_CODE.upper() not in response.text

def test_missing_security_code_is_explicit_503_and_does_not_forward(map_client, monkeypatch):
    configure(monkeypatch, security=False)
    requests = mock_upstream(monkeypatch, lambda request: pytest.fail("unconfigured proxy must not make a network request"))
    response = map_client.get("/_AMapService/v3/place/text")
    assert response.status_code == 503
    assert "安全码" in response.json()["message"]
    assert requests == []

@pytest.mark.parametrize("path,expected_host", [("v3/place/text", "restapi.amap.com"), ("v4/map/styles", "webapi.amap.com"), ("v4/map/styles/standard", "webapi.amap.com"), ("v4/map/styles-other", "restapi.amap.com")])
def test_fixed_official_upstreams_and_server_owned_security(map_client, monkeypatch, path, expected_host):
    configure(monkeypatch)
    requests = mock_upstream(monkeypatch, lambda request: httpx.Response(200, json={"status": "1", "pois": []}))
    response = map_client.get("/_AMapService/" + path, params={"key": PUBLIC_KEY, "keywords": "校园"}, headers={"Authorization": "Bearer client-private", "Cookie": "session=client-private", "Referer": "http://localhost:5173/map?private=client-private"})
    assert response.status_code == 200
    forwarded = requests[0]
    assert forwarded.url.scheme == "https" and forwarded.url.host == expected_host
    assert forwarded.url.params.get_list("key") == [PUBLIC_KEY]
    assert forwarded.url.params.get_list("jscode") == [PRIVATE_CODE]
    assert "authorization" not in forwarded.headers and "cookie" not in forwarded.headers
    assert forwarded.headers["referer"] == "http://localhost:5173/"
    assert PRIVATE_CODE not in response.text

@pytest.mark.parametrize("suffix", ["https://evil.invalid/path", "//evil.invalid/path", "%2e%2e/v3/place/text", "v3/%252e%252e/place/text", "v3\\place\\text", "v3/place:text"])
def test_invalid_paths_do_not_reach_upstream(map_client, monkeypatch, suffix):
    configure(monkeypatch)
    requests = mock_upstream(monkeypatch, lambda request: pytest.fail("invalid path must not forward"))
    assert map_client.get("/_AMapService/" + suffix).status_code == 400
    assert requests == []

@pytest.mark.parametrize("query", [("jscode", "client-override"), ("securityJsCode", "client-override"), ("key", "wrong-key"), ("jscode%00", "client-override"), ("j%2573code", "client-override")])
def test_client_security_overrides_or_key_mismatch_are_rejected(map_client, monkeypatch, query):
    configure(monkeypatch)
    requests = mock_upstream(monkeypatch, lambda request: pytest.fail("bad security parameters must not forward"))
    assert map_client.get("/_AMapService/v3/place/text", params=[query]).status_code == 400
    assert requests == []

def test_duplicate_keys_are_rejected(map_client, monkeypatch):
    configure(monkeypatch)
    response = map_client.get("/_AMapService/v3/place/text", params=[("key", PUBLIC_KEY), ("KEY", PUBLIC_KEY)])
    assert response.status_code == 400

@pytest.mark.parametrize("callback", ["ok);alert(1)//", "__proto__.x", "AMap.constructor", "Function", "x[0]", "x-y", "x" * 129])
def test_jsonp_callback_cannot_inject_javascript(map_client, monkeypatch, callback):
    configure(monkeypatch)
    requests = mock_upstream(monkeypatch, lambda request: pytest.fail("bad callback must not forward"))
    response = map_client.get("/_AMapService/v3/place/text", params={"callback": callback})
    assert response.status_code == 400 and callback not in response.text
    assert requests == []

def test_callback_cannot_echo_a_known_private_code_even_in_early_errors(map_client, monkeypatch):
    configure(monkeypatch)
    response = map_client.get("/_AMapService/v3/place/text", params={"callback": "AMap." + PRIVATE_CODE.upper(), "jscode": "client-override"})
    assert response.status_code == 400
    assert PRIVATE_CODE not in response.text and PRIVATE_CODE.upper() not in response.text

def test_json_and_jsonp_redact_private_fields_values_and_headers(map_client, monkeypatch):
    configure(monkeypatch)
    callback = "AMap._jsonp.callback_1"
    data = {"status": "1", "jscode": PRIVATE_CODE, "nested": [{"securityJsCode": PRIVATE_CODE, "description": "prefix-" + PRIVATE_CODE}], "url": "https://restapi.amap.com/v3?jscode=" + PRIVATE_CODE}
    mock_upstream(monkeypatch, lambda request: httpx.Response(200, content=(callback + "(" + json.dumps(data) + ");").encode(), headers={"content-type": "application/javascript", "set-cookie": "secret=" + PRIVATE_CODE, "x-debug-code": PRIVATE_CODE, "location": "https://evil.invalid/?secret=" + PRIVATE_CODE}))
    response = map_client.get("/_AMapService/v3/place/text", params={"callback": callback})
    assert response.status_code == 200 and response.text.startswith(callback + "(")
    payload = json.loads(response.text[len(callback) + 1:-2])
    assert "jscode" not in payload and "securityJsCode" not in payload["nested"][0]
    assert PRIVATE_CODE not in response.text
    assert "set-cookie" not in response.headers and "x-debug-code" not in response.headers and "location" not in response.headers

def test_gzip_transport_is_decoded_once_and_does_not_forward_encoding_header(map_client, monkeypatch):
    configure(monkeypatch)
    body = gzip.compress(b'{"status":"1","pois":[]}')
    mock_upstream(monkeypatch, lambda request: httpx.Response(200, content=body, headers={"content-type": "application/json", "content-encoding": "gzip"}))
    response = map_client.get("/_AMapService/v3/place/text")
    assert response.status_code == 200 and response.json()["status"] == "1"
    assert "content-encoding" not in response.headers

def test_legacy_mislabeled_json_is_parsed_and_retyped_without_forwarding_html(map_client, monkeypatch):
    configure(monkeypatch)
    mock_upstream(monkeypatch, lambda request: httpx.Response(200, json={"status": "1"}, headers={"content-type": "text/html"}))
    response = map_client.get("/_AMapService/v3/place/text")
    assert response.status_code == 200 and response.json()["status"] == "1"
    assert response.headers["content-type"].startswith("application/json")

@pytest.mark.parametrize("status,mime,body", [(302, "application/json", b'{}'), (500, "text/html", PRIVATE_CODE.encode()), (200, "text/html", b'<script>alert(1)</script>'), (200, "application/javascript", b'ok({});alert(1)'), (200, "application/json", b'{"value":NaN}')])
def test_redirects_errors_active_content_and_invalid_json_are_not_forwarded(map_client, monkeypatch, status, mime, body):
    configure(monkeypatch)
    requests = mock_upstream(monkeypatch, lambda request: httpx.Response(status, content=body, headers={"content-type": mime, "location": "https://evil.invalid"}))
    response = map_client.get("/_AMapService/v3/place/text", params={"callback": "ok"})
    assert response.status_code == 502 and PRIVATE_CODE not in response.text
    assert len(requests) == 1 and requests[0].url.host == "restapi.amap.com"
    assert "location" not in response.headers

def test_response_size_and_transport_exception_are_bounded_and_sanitized(map_client, monkeypatch):
    configure(monkeypatch)
    monkeypatch.setattr(proxy, "MAX_RESPONSE_BYTES", 16)
    mock_upstream(monkeypatch, lambda request: httpx.Response(200, content=b"x" * 32))
    assert map_client.get("/_AMapService/v3/place/text").status_code == 502
    def timeout(request):
        raise httpx.ReadTimeout("https://restapi.amap.com/?jscode=" + PRIVATE_CODE, request=request)
    mock_upstream(monkeypatch, timeout)
    response = map_client.get("/_AMapService/v3/place/text")
    assert response.status_code == 504 and PRIVATE_CODE not in response.text

@pytest.mark.parametrize("headers", [{"Origin": "https://evil.invalid"}, {"Referer": "https://evil.invalid/page"}, {"Sec-Fetch-Site": "cross-site"}, {"Origin": "http://[broken"}])
def test_cross_site_or_malformed_origins_do_not_forward(map_client, monkeypatch, headers):
    configure(monkeypatch)
    requests = mock_upstream(monkeypatch, lambda request: pytest.fail("cross-site proxy must not forward"))
    assert map_client.get("/_AMapService/v3/place/text", headers=headers).status_code == 403
    assert requests == []

def test_remote_client_is_rejected(monkeypatch):
    configure(monkeypatch)
    application = FastAPI()
    application.include_router(proxy.router)
    with TestClient(application, base_url="http://localhost", client=("198.51.100.7", 51000)) as client:
        assert client.get("/_AMapService/v3/place/text").status_code == 403

def test_private_parameters_are_redacted_from_httpx_httpcore_and_access_logs(map_client, monkeypatch, caplog):
    configure(monkeypatch)
    caplog.set_level(logging.DEBUG, logger="httpx")
    caplog.set_level(logging.DEBUG, logger="httpcore.http11")
    caplog.set_level(logging.INFO, logger="uvicorn.access")
    def reply(request):
        logging.getLogger("httpcore.http11").debug("response header private=%s", PRIVATE_CODE)
        return httpx.Response(200, json={"status": "1"})
    mock_upstream(monkeypatch, reply)
    assert map_client.get("/_AMapService/v3/place/text").status_code == 200
    logging.getLogger("uvicorn.access").info('%s - "%s %s HTTP/%s" %s', "127.0.0.1", "GET", "/_AMapService/v3/place/text?jscode=" + PRIVATE_CODE, "1.1", 200)
    assert PRIVATE_CODE not in caplog.text
    assert "[redacted]" in caplog.text
