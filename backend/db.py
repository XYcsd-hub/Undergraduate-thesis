import os
from sqlalchemy import create_engine
from sqlalchemy.engine import make_url
from sqlalchemy.orm import DeclarativeBase, sessionmaker
from config import DATABASE_URL

TEST_DATABASE_URL = os.getenv("TEST_DATABASE_URL")
if TEST_DATABASE_URL:
    test_database = make_url(TEST_DATABASE_URL)
    if test_database.get_backend_name() == "mysql" and (
        not test_database.database
        or test_database.database.lower() == "undergraduate"
        or "test" not in test_database.database.lower()
    ):
        raise RuntimeError("TEST_DATABASE_URL 必须指向名称含 test 的独立 MySQL 测试库")
engine = create_engine(TEST_DATABASE_URL or DATABASE_URL, pool_pre_ping=True, pool_recycle=3600)
SessionLocal = sessionmaker(bind=engine, autoflush=False, expire_on_commit=False)

class Base(DeclarativeBase):
    pass

def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
