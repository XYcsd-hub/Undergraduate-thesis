"""Real MySQL/API/browser verification in a newly created disposable local database.

Passwords and session tokens exist only in process memory/environment. This script
never connects the application to the normal database and preserves its new test
database for inspection. It starts and stops only the child servers it created.
"""
import json
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
import tempfile
import time
import uuid

import httpx
from sqlalchemy import create_engine, text
from sqlalchemy.engine import URL


ROOT = Path(__file__).resolve().parent.parent


def free_port():
    with socket.socket() as connection:
        connection.bind(("127.0.0.1", 0))
        return connection.getsockname()[1]


def wait_ready(url, process):
    deadline = time.monotonic() + 35
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError("Local verification server stopped before becoming ready")
        try:
            if httpx.get(url, timeout=1).status_code < 500:
                return
        except httpx.RequestError:
            pass
        time.sleep(0.2)
    raise RuntimeError("Local verification server did not become ready")


def main():
    os.chdir(ROOT / "backend")
    from config import DB_HOST, DB_PORT, DB_USERNAME, DB_PASSWORD
    if DB_HOST not in {"127.0.0.1", "localhost", "::1"}:
        raise RuntimeError("Live verification requires local MySQL")
    if not DB_USERNAME or DB_PASSWORD is None:
        raise RuntimeError("Local MySQL environment variables are missing")
    node = shutil.which("node")
    if not node:
        raise RuntimeError("Node runtime is required")
    database = "undergraduate_test_live_" + uuid.uuid4().hex
    server = create_engine(URL.create("mysql+pymysql", username=DB_USERNAME, password=DB_PASSWORD,
                                      host=DB_HOST, port=DB_PORT), hide_parameters=True)
    try:
        with server.connect() as connection:
            exists = connection.execute(text("SELECT SCHEMA_NAME FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = :name"), {"name": database}).first()
        if exists:
            raise RuntimeError("Refusing to reuse an existing verification database")
    finally:
        server.dispose()
    os.environ["TEST_DATABASE_URL"] = URL.create(
        "mysql+pymysql", username=DB_USERNAME, password=DB_PASSWORD, host=DB_HOST,
        port=DB_PORT, database=database, query={"charset": "utf8mb4"}
    ).render_as_string(hide_password=False)
    from init_db import initialize_database
    from bootstrap import create_initial_admin
    from seed_demo import seed_demo_assets
    from db import engine
    initialize_database()
    password = secrets.token_urlsafe(24)
    create_initial_admin(password=password, username="liveadmin")
    seed_demo_assets()
    engine.dispose()
    temp_root = Path("D:/Data/.temp")
    temp_root.mkdir(parents=True, exist_ok=True)
    logs = Path(tempfile.mkdtemp(prefix="thesis-live-", dir=temp_root))
    artifacts = ROOT / "verification"
    artifacts.mkdir(exist_ok=True)
    screenshot_dir = artifacts / "screenshots"
    screenshot_dir.mkdir(exist_ok=True)
    report = {"database": database, "logs": str(logs), "startedAt": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
              "databasePreserved": True, "apiContract": "pending", "browser": "pending", "restartPersistence": "pending",
              "liveAMap": "not tested; no key configured", "liveDeepSeek": "not tested; no external request made"}
    children = []
    handles = []
    child_env = dict(os.environ)
    creation_flags = subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0

    def launch(command, name, cwd):
        handle = (logs / (name + ".log")).open("w", encoding="utf-8")
        handles.append(handle)
        process = subprocess.Popen(command, cwd=cwd, env=child_env, stdout=handle, stderr=subprocess.STDOUT,
                                   creationflags=creation_flags)
        children.append(process)
        return process

    try:
        backend_port, frontend_port = free_port(), free_port()
        backend_origin, frontend_origin = f"http://127.0.0.1:{backend_port}", f"http://127.0.0.1:{frontend_port}"
        backend = launch([sys.executable, "-m", "uvicorn", "app:app", "--host", "127.0.0.1", "--port", str(backend_port)], "api", ROOT / "backend")
        wait_ready(backend_origin + "/openapi.json", backend)
        with httpx.Client(base_url=backend_origin, timeout=10) as client:
            registered = client.post("/api/auth/register", json={"username": "liveuser", "password": password, "name": "联调使用者"})
            if registered.status_code != 200:
                raise RuntimeError("Unable to create isolated test user")
            def token(username):
                response = client.post("/api/auth/login", json={"username": username, "password": password})
                if response.status_code != 200:
                    raise RuntimeError("Unable to authenticate isolated account")
                return response.json()["data"]["token"]
            child_env.update(CONTRACT_API_URL=backend_origin, CONTRACT_ADMIN_TOKEN=token("liveadmin"),
                             CONTRACT_USER_TOKEN=token("liveuser"), CONTRACT_TEST_DISPOSABLE="1")
        print("Real API form contract verification started; database=" + database, flush=True)
        contract = launch([node, "--test", "tests/contracts.test.mjs"], "contracts", ROOT / "frontend")
        if contract.wait(timeout=70) != 0:
            report["apiContract"] = "failed"
            raise RuntimeError("API form contract verification failed; inspect its redacted log")
        report["apiContract"] = "passed"
        child_env.update(VITE_API_PROXY_TARGET=backend_origin, VITE_AMAP_KEY="", VITE_AMAP_SERVICE_HOST="",
                         LIVE_FRONTEND_URL=frontend_origin, LIVE_ADMIN_USERNAME="liveadmin", LIVE_ADMIN_PASSWORD=password,
                         LIVE_USER_USERNAME="liveuser", LIVE_USER_PASSWORD=password, LIVE_TEST_DISPOSABLE="1",
                         LIVE_ARTIFACT_DIR=str(logs / "screenshots"))
        frontend = launch([node, "node_modules/vite/bin/vite.js", "--host", "127.0.0.1", "--port", str(frontend_port), "--strictPort"], "frontend", ROOT / "frontend")
        wait_ready(frontend_origin, frontend)
        print("Real browser + API + MySQL workflow verification started", flush=True)
        browser = launch([node, "tests/live-browser.mjs"], "browser", ROOT / "frontend")
        if browser.wait(timeout=240) != 0:
            report["browser"] = "failed"
            raise RuntimeError("Live browser verification failed; inspect its redacted log")
        report["browser"] = "passed"
        headers = {"Authorization": "Bearer " + child_env["CONTRACT_ADMIN_TOKEN"]}
        def persistent_snapshot():
            with httpx.Client(base_url=backend_origin, timeout=10, headers=headers) as client:
                snapshot = {}
                for route in ("vehicles", "parking-lots", "accounts"):
                    response = client.get("/api/" + route)
                    if response.status_code != 200:
                        raise RuntimeError("Persistence verification request failed")
                    snapshot[route] = response.json()["data"]
                return snapshot
        before_restart = persistent_snapshot()
        backend.terminate()
        backend.wait(timeout=10)
        restarted = launch([sys.executable, "-m", "uvicorn", "app:app", "--host", "127.0.0.1", "--port", str(backend_port)], "api-restarted", ROOT / "backend")
        wait_ready(backend_origin + "/openapi.json", restarted)
        if persistent_snapshot() != before_restart:
            raise RuntimeError("Application restart unexpectedly changed persisted records")
        report["restartPersistence"] = "passed; real API process restarted, existing session and asset/account records preserved"
        report["result"] = "passed"
    except Exception as exc:
        report["result"] = "failed"
        report["failureType"] = type(exc).__name__
        print("Verification failed (" + type(exc).__name__ + "); logs=" + str(logs), flush=True)
    finally:
        for process in reversed(children):
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait(timeout=5)
        for handle in handles:
            handle.close()
        report["childServersStopped"] = all(p.poll() is not None for p in children)
        report["finishedAt"] = time.strftime("%Y-%m-%dT%H:%M:%S%z")
        report["screenshots"] = []
        if (logs / "screenshots").exists():
            for screenshot in (logs / "screenshots").glob("*.png"):
                destination = screenshot_dir / screenshot.name
                shutil.copy2(screenshot, destination)
                report["screenshots"].append(str(destination.relative_to(ROOT)))
        (artifacts / "live-check.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
        (artifacts / (database + ".json")).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2), flush=True)
    return 0 if report.get("result") == "passed" else 1


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print("Live verification initialization failed: " + type(exc).__name__, flush=True)
        raise SystemExit(1) from None
