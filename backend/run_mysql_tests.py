"""Run tests in a named local MySQL test database without command-line passwords."""
import argparse
import os
from pathlib import Path
import re
import uuid

def main():
    parser = argparse.ArgumentParser(description="显式初始化并重建独立本机 MySQL 测试库；绝不使用正式库")
    parser.add_argument("--database", default=None, help="可选的新独立库名，必须以 undergraduate_test_ 开头且尚不存在")
    parser.add_argument("--suite", choices=("all", "mysql"), default="all")
    args, pytest_args = parser.parse_known_args()
    database = args.database or ("undergraduate_test_" + uuid.uuid4().hex)
    if not re.fullmatch(r"[A-Za-z0-9_]{1,64}", database) or not database.startswith("undergraduate_test_"):
        parser.exit(1, "测试库名须为 1-64 位字母数字下划线，以 undergraduate_test_ 开头\n")
    os.chdir(Path(__file__).resolve().parent)
    try:
        from config import DB_HOST, DB_PORT, DB_USERNAME, DB_PASSWORD
        from sqlalchemy import create_engine, text
        from sqlalchemy.engine import URL
        if not DB_USERNAME or DB_PASSWORD is None:
            raise RuntimeError("请先设置本机 DB_USERNAME 和 DB_PASSWORD")
        server = create_engine(URL.create("mysql+pymysql", username=DB_USERNAME, password=DB_PASSWORD, host=DB_HOST, port=DB_PORT), hide_parameters=True)
        try:
            with server.connect() as connection:
                exists = connection.execute(text("SELECT SCHEMA_NAME FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = :name"), {"name": database}).first()
            if exists:
                raise ValueError("指定测试库已经存在，拒绝重建；请使用自动生成的全新库名")
        finally:
            server.dispose()
        os.environ["TEST_DATABASE_URL"] = URL.create("mysql+pymysql", username=DB_USERNAME, password=DB_PASSWORD, host=DB_HOST, port=DB_PORT, database=database, query={"charset": "utf8mb4"}).render_as_string(hide_password=False)
        os.environ["ALLOW_DATABASE_RESET"] = database
        from init_db import initialize_database
        initialize_database()
        output = Path("D:/Data/.temp") / ("thesis-mysql-tests-" + uuid.uuid4().hex)
        output.mkdir(parents=True, exist_ok=False)
    except (ValueError, RuntimeError) as exc:
        parser.exit(1, str(exc) + "\n")
    except Exception:
        parser.exit(1, "独立测试库初始化失败，请检查本机 MySQL 与依赖；不会输出连接凭据\n")
    import pytest
    print("本次专用测试库：" + database, flush=True)
    tests = ["tests/test_mysql_integration.py", "tests/test_login_race.py"] if args.suite == "mysql" else ["tests"]
    status = pytest.main([*tests, "-p", "no:cacheprovider", "--basetemp", str(output), *(pytest_args or ["-q"])])
    print("保留本次测试库供核查与后续清理：" + database, flush=True)
    return status

if __name__ == "__main__":
    raise SystemExit(main())
