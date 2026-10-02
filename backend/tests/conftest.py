import os
os.environ.setdefault("TEST_DATABASE_URL", "sqlite:///./test_migration.db")

import pytest
from fastapi.testclient import TestClient
import app as backend
from db import Base, engine

@pytest.fixture(autouse=True)
def reset_database():
    Base.metadata.drop_all(engine)
    Base.metadata.create_all(engine)
    backend.initialize_defaults()
    yield

@pytest.fixture
def client():
    with TestClient(backend.app, raise_server_exceptions=False) as test_client:
        yield test_client

@pytest.fixture
def admin_headers(client):
    result=client.post("/api/auth/login",json={"username":"admin","password":"123456"}).json()
    return {"Authorization":"Bearer "+result["data"]["token"]}

@pytest.fixture
def user_headers(client):
    result=client.post("/api/auth/login",json={"username":"user1","password":"123456"}).json()
    return {"Authorization":"Bearer "+result["data"]["token"]}
