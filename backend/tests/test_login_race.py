"""MySQL regression: stale password verification cannot mint an unrevoked session."""
from concurrent.futures import ThreadPoolExecutor
from threading import Event
from types import SimpleNamespace

import pytest
from fastapi.testclient import TestClient
from sqlalchemy.exc import OperationalError

import modules.accounts.routes as auth
from app import app
from db import SessionLocal, engine
from models import SystemSetting

pytestmark = pytest.mark.skipif(engine.dialect.name != "mysql", reason="requires isolated MySQL row-lock testing")


def test_login_serializes_password_verification_with_password_change(client, admin_headers, monkeypatch):
    target = next(row for row in client.get("/api/accounts", headers=admin_headers).json()["data"] if row["username"] == "user1")
    verified = Event()
    release_login = Event()
    original_hasher = auth.ph

    def paused_verify(encoded, password):
        valid = original_hasher.verify(encoded, password)
        verified.set()
        assert release_login.wait(10), "test did not release the paused login"
        return valid

    monkeypatch.setattr(auth, "ph", SimpleNamespace(verify=paused_verify, hash=original_hasher.hash))
    with TestClient(app, raise_server_exceptions=False) as login_client, TestClient(app, raise_server_exceptions=False) as change_client:
        with ThreadPoolExecutor(max_workers=2) as executor:
            login_future = executor.submit(login_client.post, "/api/auth/login", json={"username": "user1", "password": "123456"})
            try:
                assert verified.wait(10), "login did not reach password verification"
                # MySQL NOWAIT supplies direct evidence of lock ownership. Without
                # the login lock, this query succeeds and the test fails immediately.
                with SessionLocal() as probe:
                    with pytest.raises(OperationalError) as blocked:
                        probe.query(SystemSetting).filter_by(settingKey="business_write_lock").with_for_update(nowait=True).first()
                    assert blocked.value.orig.args[0] == 3572
                    probe.rollback()
                change_future = executor.submit(change_client.put, f"/api/accounts/{target['id']}", headers=admin_headers, json={"password": "changed-password"})
            finally:
                release_login.set()
            login_response = login_future.result(timeout=15)
            change_response = change_future.result(timeout=15)
    assert login_response.status_code == 200
    assert change_response.status_code == 200
    token = login_response.json()["data"]["token"]
    assert client.get("/api/auth/me", headers={"Authorization": "Bearer " + token}).status_code == 401
