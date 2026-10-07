import os
from pathlib import Path
from sqlalchemy.engine import URL
from dotenv import load_dotenv

load_dotenv(Path(__file__).resolve().parents[1] / ".env")

DB_HOST = "localhost"
DB_PORT = 3306
DB_NAME = "undergraduate"
DB_USERNAME = os.getenv("DB_USERNAME")
DB_PASSWORD = os.getenv("DB_PASSWORD")
if not os.getenv("TEST_DATABASE_URL") and (DB_USERNAME is None or DB_PASSWORD is None):
    raise RuntimeError("请在环境变量或 backend/.env 中配置 DB_USERNAME 和 DB_PASSWORD")
DATABASE_URL = URL.create("mysql+pymysql", username=DB_USERNAME, password=DB_PASSWORD,
                           host=DB_HOST, port=DB_PORT, database=DB_NAME,
                           query={"charset":"utf8mb4"}).render_as_string(hide_password=False)
DEEPSEEK_API_KEY = os.getenv("DEEPSEEK_API_KEY", "")
DEEPSEEK_MODEL = os.getenv("DEEPSEEK_MODEL", "deepseek-flash")

def positive_integer(name, default, maximum):
    try:
        value = int(os.getenv(name, str(default)))
    except ValueError:
        raise RuntimeError(f"{name} 必须是正整数") from None
    if not 1 <= value <= maximum:
        raise RuntimeError(f"{name} 必须在 1 到 {maximum} 之间")
    return value

SESSION_HOURS = positive_integer("SESSION_HOURS", 8, 168)
APP_HOST = os.getenv("APP_HOST", "127.0.0.1")
APP_PORT = positive_integer("APP_PORT", 8080, 65535)
