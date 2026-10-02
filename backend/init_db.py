"""Create the configured database if needed and run Alembic migrations.

Set TEST_DATABASE_URL to target an isolated MySQL database during integration
testing. The production database name is deliberately rejected in that mode.
"""
import os
import subprocess
import sys
from sqlalchemy import create_engine, text
from sqlalchemy.engine import URL, make_url
from config import DB_HOST, DB_PORT, DB_NAME, DB_USERNAME, DB_PASSWORD

test_url = os.getenv("TEST_DATABASE_URL")
if test_url:
    target_url = make_url(test_url)
    if target_url.get_backend_name() != "mysql" or not target_url.database:
        raise SystemExit("TEST_DATABASE_URL 必须指向独立的 MySQL 测试数据库")
    if target_url.database.lower() == DB_NAME or "test" not in target_url.database.lower():
        raise SystemExit("测试初始化只允许名称包含 test 的独立数据库，拒绝 undergraduate")
    server_url = URL.create(
        target_url.drivername,
        username=target_url.username,
        password=target_url.password,
        host=target_url.host,
        port=target_url.port,
        query=target_url.query,
    )
    target_database = target_url.database
else:
    target_database = DB_NAME
    server_url=URL.create("mysql+pymysql",username=DB_USERNAME,password=DB_PASSWORD,host=DB_HOST,port=DB_PORT,query={"charset":"utf8mb4"})
engine=create_engine(server_url)
with engine.begin() as conn:
    database_identifier=engine.dialect.identifier_preparer.quote(target_database)
    conn.execute(text(f"CREATE DATABASE IF NOT EXISTS {database_identifier} CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs"))
result=subprocess.run([sys.executable,"-m","alembic","upgrade","head"],check=False)
raise SystemExit(result.returncode)
