"""Explicit database creation and Alembic upgrade; importing this module is safe."""
import argparse
from pathlib import Path
import os
from alembic import command
from alembic.config import Config
from alembic.script import ScriptDirectory
from sqlalchemy import create_engine, inspect, text
from sqlalchemy.engine import URL, make_url
from config import DB_NAME, DATABASE_URL

BACKEND_DIR = Path(__file__).resolve().parent

def migration_config():
    config = Config(str(BACKEND_DIR / "alembic.ini"))
    config.set_main_option("script_location", str(BACKEND_DIR / "migrations"))
    config.set_main_option("prepend_sys_path", str(BACKEND_DIR))
    return config

def initialize_database(adopt_legacy=False):
    test_url = os.getenv("TEST_DATABASE_URL")
    target_url = make_url(test_url or DATABASE_URL)
    if test_url and (target_url.get_backend_name() != "mysql" or not target_url.database or target_url.database.lower() == DB_NAME or "test" not in target_url.database.lower()):
        raise ValueError("TEST_DATABASE_URL 必须指向名称含 test 的独立 MySQL 测试库，不能指向 undergraduate")
    server_url = URL.create(target_url.drivername, username=target_url.username, password=target_url.password, host=target_url.host, port=target_url.port, query=target_url.query)
    server = create_engine(server_url, hide_parameters=True)
    try:
        with server.begin() as connection:
            identifier = server.dialect.identifier_preparer.quote(target_url.database)
            connection.execute(text(f"CREATE DATABASE IF NOT EXISTS {identifier} CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs"))
    finally:
        server.dispose()
    target = create_engine(target_url, hide_parameters=True)
    config = migration_config()
    try:
        with target.connect() as connection:
            inspector = inspect(connection)
            tables = set(inspector.get_table_names())
            if tables and "alembic_version" not in tables:
                if not adopt_legacy:
                    raise ValueError("数据库已有未登记迁移的表；请备份并只读核查后，使用 --adopt-legacy 显式接管原始版本")
                baseline = ScriptDirectory.from_config(config).get_revision("0001_initial_schema").module.BASELINE_COLUMNS
                if tables != set(baseline) or any({column["name"] for column in inspector.get_columns(table)} != set(columns) for table, columns in baseline.items()):
                    raise ValueError("现有结构与原始版本不一致，拒绝自动接管；请保留备份并人工核查")
                config.attributes["connection"] = connection
                command.stamp(config, "0001_initial_schema")
                connection.commit()
            config.attributes["connection"] = connection
            command.upgrade(config, "head")
            connection.commit()
    finally:
        target.dispose()

def main():
    parser = argparse.ArgumentParser(description="显式创建数据库并迁移；不会创建账户或演示资产")
    parser.add_argument("--adopt-legacy", action="store_true", help="显式接管列结构完全匹配原始版本的未登记旧库")
    args = parser.parse_args()
    try:
        initialize_database(adopt_legacy=args.adopt_legacy)
    except (ValueError, RuntimeError) as exc:
        parser.exit(1, str(exc) + "\n")
    except Exception:
        parser.exit(1, "数据库初始化或迁移失败；请核查本机 MySQL 权限与备份，不会输出连接信息或 SQL 参数\n")
    print("数据库迁移完成；管理员和演示资产需要另行显式初始化")

if __name__ == "__main__":
    main()
