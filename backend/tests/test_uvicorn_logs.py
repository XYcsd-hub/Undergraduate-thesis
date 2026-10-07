"""Read actual child Uvicorn stdout/stderr, not TestClient/caplog substitutes."""
import asyncio
import os
from pathlib import Path
import socket
import subprocess
import sys
import time
import uuid

import httpx
import pytest

BACKEND = Path(__file__).resolve().parents[1]
WRAPPER = Path(__file__).with_name("uvicorn_fault_app.py")

def run_real_request(tmp_path, route, control=False):
    secret = "synthetic-private-sentinel-" + uuid.uuid4().hex
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        port = listener.getsockname()[1]
    env = os.environ.copy()
    for key in ("DB_USERNAME", "DB_PASSWORD", "DEEPSEEK_API_KEY", "BOOTSTRAP_ADMIN_PASSWORD", "ALLOW_DATABASE_RESET"):
        env.pop(key, None)
    env["TEST_DATABASE_URL"] = "sqlite:///" + (tmp_path / "log_server_test.db").as_posix()
    env["THESIS_LOG_TEST_SENTINEL"] = secret
    env["PYTHONUNBUFFERED"] = "1"
    env["PYTHONUTF8"] = "1"
    stdout_path = tmp_path / "server.stdout.log"
    stderr_path = tmp_path / "server.stderr.log"
    arguments = [sys.executable, "-B", str(WRAPPER), "--port", str(port)]
    if control:
        arguments.append("--control")
    with stdout_path.open("wb") as stdout, stderr_path.open("wb") as stderr:
        process = subprocess.Popen(arguments, cwd=BACKEND, env=env, stdout=stdout, stderr=stderr,
                                   creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0)
        try:
            with httpx.Client(base_url=f"http://127.0.0.1:{port}", timeout=3, trust_env=False) as client:
                deadline = time.monotonic() + 15
                while True:
                    if process.poll() is not None:
                        pytest.fail("isolated Uvicorn exited before startup; inspect its temporary logs")
                    try:
                        health = client.get("/__tests__/health")
                        if health.status_code == 200:
                            break
                    except httpx.TransportError:
                        pass
                    if time.monotonic() > deadline:
                        pytest.fail("isolated Uvicorn startup timed out")
                    time.sleep(0.05)
                response = client.get(route)
                # A subsequent live response ensures the worker processed the
                # prior request/background failure and remains operational.
                assert client.get("/__tests__/health").status_code == 200
                if "fault" in route:
                    deadline = time.monotonic() + 3
                    while "request_failure" not in stderr_path.read_text(encoding="utf-8", errors="replace"):
                        if time.monotonic() > deadline:
                            pytest.fail("the real server did not emit its sanitized diagnostic")
                        time.sleep(0.02)
        finally:
            process.terminate()
            try:
                process.wait(timeout=5)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait(timeout=5)
    logs = stdout_path.read_text(encoding="utf-8", errors="replace") + stderr_path.read_text(encoding="utf-8", errors="replace")
    return response, logs, secret

@pytest.mark.parametrize("route", ["/__tests__/runtime-fault", "/__tests__/sql-fault"])
def test_real_uvicorn_contains_unhandled_exception_messages(tmp_path, route):
    response, logs, secret = run_real_request(tmp_path, route)
    assert response.status_code == 500
    result = response.json()
    assert result["success"] is False and result["data"] is None
    assert "错误编号" in result["message"]
    assert secret not in response.text
    assert secret not in logs
    assert "request_failure" in logs
    assert "Exception in ASGI application" not in logs

def test_handler_only_control_proves_real_uvicorn_rethrows_after_sanitized_response(tmp_path):
    response, logs, secret = run_real_request(tmp_path, "/__tests__/runtime-fault", control=True)
    assert response.status_code == 500 and secret not in response.text
    assert secret in logs
    assert "Exception in ASGI application" in logs

@pytest.mark.parametrize("route,status", [("/__tests__/http-error", 403), ("/__tests__/validation?count=invalid", 400), ("/api/vehicles", 401), ("/__tests__/conflict-error", 409)])
def test_real_uvicorn_preserves_expected_wrapped_error_handlers(tmp_path, route, status):
    response, logs, secret = run_real_request(tmp_path, route)
    assert response.status_code == status
    assert response.json()["success"] is False
    assert secret not in response.text and secret not in logs

@pytest.mark.parametrize("route,body", [("/__tests__/background-fault", '{"ready":true}'), ("/__tests__/stream-fault", "partial")])
def test_real_uvicorn_contains_faults_after_response_start(tmp_path, route, body):
    response, logs, secret = run_real_request(tmp_path, route)
    assert response.status_code == 200 and response.text == body
    assert secret not in response.text and secret not in logs
    assert "request_failure" in logs
    assert "Exception in ASGI application" not in logs

@pytest.mark.parametrize("started", [False, True])
def test_error_output_send_failure_does_not_escape_with_original_context(caplog, started):
    from web.errors import SanitizedExceptionMiddleware, unknown_error
    original_secret = "synthetic-original-error-sentinel"
    output_secret = "synthetic-output-error-sentinel"
    async def downstream(scope, receive, send):
        if started:
            await send({"type": "http.response.start", "status": 200, "headers": []})
            await send({"type": "http.response.body", "body": b"partial", "more_body": True})
        raise RuntimeError(original_secret)
    async def send(message):
        if not started or (message["type"] == "http.response.body" and not message.get("more_body", False)):
            raise RuntimeError(output_secret)
    async def receive():
        return {"type": "http.request", "body": b"", "more_body": False}
    middleware = SanitizedExceptionMiddleware(downstream, error_handler=unknown_error)
    asyncio.run(middleware({"type": "http", "method": "GET", "path": "/", "headers": []}, receive, send))
    assert "error_response_failure" in caplog.text
    assert original_secret not in caplog.text and output_secret not in caplog.text
