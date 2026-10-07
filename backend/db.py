import os
from sqlalchemy import create_engine, inspect, text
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
active_url = TEST_DATABASE_URL or DATABASE_URL
engine_options = {"pool_pre_ping": True, "pool_recycle": 3600, "hide_parameters": True}
if make_url(active_url).get_backend_name() == "mysql":
    engine_options["isolation_level"] = "READ COMMITTED"
engine = create_engine(active_url, **engine_options)
SessionLocal = sessionmaker(bind=engine, autoflush=False, expire_on_commit=False)

class Base(DeclarativeBase):
    pass

SCHEMA_REVISION = "0002_integrity_security"

def check_schema_current(bind=None):
    """Read-only startup check; schema changes belong to explicit initialization."""
    bind = bind or engine
    inspector = inspect(bind)
    if "alembic_version" not in inspector.get_table_names():
        raise RuntimeError("数据库尚未初始化，请先运行 backend/init_db.py；启动不会自动建表")
    if hasattr(bind, "connect"):
        with bind.connect() as connection:
            versions = connection.execute(text("SELECT version_num FROM alembic_version")).scalars().all()
    else:
        versions = bind.execute(text("SELECT version_num FROM alembic_version")).scalars().all()
    if versions != [SCHEMA_REVISION]:
        raise RuntimeError("数据库版本不是当前版本，请备份后显式运行 backend/init_db.py")
    import models  # Register metadata only; never create tables here.
    for table in Base.metadata.sorted_tables:
        if not inspector.has_table(table.name):
            raise RuntimeError("数据库结构不完整，请检查迁移状态")
        existing = {column["name"] for column in inspector.get_columns(table.name)}
        if not {column.name for column in table.columns}.issubset(existing):
            raise RuntimeError("数据库字段不完整，请检查迁移状态")
    query = text("SELECT id FROM app_settings WHERE settingKey = :key")
    if hasattr(bind, "connect"):
        with bind.connect() as connection:
            lock_exists = connection.execute(query, {"key": "business_write_lock"}).first()
    else:
        lock_exists = bind.execute(query, {"key": "business_write_lock"}).first()
    if not lock_exists:
        raise RuntimeError("数据库写入锁记录缺失，请检查迁移状态")

def get_db():
    db = SessionLocal()
    try:
        yield db
    except Exception:
        db.rollback()
        raise
    finally:
        db.close()
