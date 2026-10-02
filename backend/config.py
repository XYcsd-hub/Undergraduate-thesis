import os
from sqlalchemy.engine import URL
from dotenv import load_dotenv

load_dotenv()

DB_HOST = "localhost"
DB_PORT = 3306
DB_NAME = "undergraduate"
DB_USERNAME = os.getenv("DB_USERNAME") or os.getenv("DN_USERNAME")
DB_PASSWORD = os.getenv("DB_PASSWORD")
if not os.getenv("TEST_DATABASE_URL") and (DB_USERNAME is None or DB_PASSWORD is None):
    raise RuntimeError("请在环境变量或 backend/.env 中配置 DB_USERNAME 和 DB_PASSWORD")
DATABASE_URL = URL.create("mysql+pymysql", username=DB_USERNAME, password=DB_PASSWORD,
                           host=DB_HOST, port=DB_PORT, database=DB_NAME,
                           query={"charset":"utf8mb4"}).render_as_string(hide_password=False)
DEEPSEEK_API_KEY = os.getenv("DEEPSEEK_API_KEY", "")
DEEPSEEK_MODEL = os.getenv("DEEPSEEK_MODEL", "deepseek-flash")
