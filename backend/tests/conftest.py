import os
import tempfile
from pathlib import Path

# Tests use a new temporary SQLite DB unless an explicitly disposable MySQL DB is provided.
_test_dir = None
if not os.getenv("TEST_DATABASE_URL"):
    temp_root = Path("D:/Data/.temp")
    temp_root.mkdir(parents=True, exist_ok=True)
    _test_dir = tempfile.TemporaryDirectory(prefix="campus-ev-tests-", dir=temp_root)
    os.environ["TEST_DATABASE_URL"] = "sqlite:///" + str(Path(_test_dir.name) / "api.db").replace("\\", "/")

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import text
from sqlalchemy.engine import make_url
import app as backend
from auth import ph
from db import Base, engine, SessionLocal, SCHEMA_REVISION
from domain import now
from models import Account, SystemSetting
from seed_demo import seed_demo_assets

_test_url = make_url(os.environ["TEST_DATABASE_URL"])
if _test_url.get_backend_name() == "mysql" and (
    not (_test_url.database or "").startswith("undergraduate_test_")
    or os.getenv("ALLOW_DATABASE_RESET") != _test_url.database
):
    raise RuntimeError("MySQL tests require a disposable undergraduate_test_ database and matching ALLOW_DATABASE_RESET")

_password_hash = ph.hash("123456")

def pytest_sessionfinish(session, exitstatus):
    engine.dispose()
    if _test_dir is not None:
        _test_dir.cleanup()

@pytest.fixture(autouse=True)
def reset_database():
    Base.metadata.drop_all(engine)
    Base.metadata.create_all(engine)
    with engine.begin() as connection:
        connection.execute(text("CREATE TABLE IF NOT EXISTS alembic_version (version_num VARCHAR(32) NOT NULL PRIMARY KEY)"))
        connection.execute(text("DELETE FROM alembic_version"))
        connection.execute(text("INSERT INTO alembic_version (version_num) VALUES (:version)"), {"version": SCHEMA_REVISION})
    with SessionLocal.begin() as db:
        db.add(SystemSetting(settingKey="business_write_lock", settingValue="1"))
        for username, name, role in (("admin", "管理员", "admin"), ("user1", "使用者", "user")):
            db.add(Account(username=username, name=name, role=role, passwordHash=_password_hash, createTime=now()))
    seed_demo_assets()
    yield

@pytest.fixture
def client():
    with TestClient(backend.app, raise_server_exceptions=False) as test_client:
        yield test_client

@pytest.fixture
def admin_headers(client):
    result = client.post("/api/auth/login", json={"username": "admin", "password": "123456"}).json()
    return {"Authorization": "Bearer " + result["data"]["token"]}

@pytest.fixture
def user_headers(client):
    result = client.post("/api/auth/login", json={"username": "user1", "password": "123456"}).json()
    return {"Authorization": "Bearer " + result["data"]["token"]}
