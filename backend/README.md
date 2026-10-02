# 校园共享电动车管理后端

运行环境为 Python 3.11+ 和 MySQL 8.0+。服务使用 FastAPI、SQLAlchemy、PyMySQL 和 Alembic，监听 `8080`，API 前缀为 `/api`。

## 配置与启动（Windows）

安装并启动本机 MySQL，然后从 `.env.example` 复制出 `.env` 并填写 `DB_USERNAME`、`DB_PASSWORD`。DeepSeek 诊断可选设置 `DEEPSEEK_API_KEY` 和 `DEEPSEEK_MODEL`（默认 `deepseek-flash`）。

运行 `start.bat` 会创建 Python 虚拟环境、安装固定版本依赖、创建不存在的 `undergraduate` 数据库、运行 Alembic 迁移并启动服务。也可在此目录手动运行 `py -m venv .venv`、`.venv\Scripts\pip install -r requirements.txt`、`.venv\Scripts\python init_db.py` 和 `.venv\Scripts\python -m uvicorn app:app --host 0.0.0.0 --port 8080`。

数据库固定使用 `localhost:3306/undergraduate`、`utf8mb4` 和大小写敏感的 `utf8mb4_0900_as_cs`。初始化会创建 `admin` 与 `user1`（密码均为 `123456`），不会覆盖已有账号或业务数据。请首次登录后修改默认密码。

## 开发与迁移

直接依赖约束见 `requirements.txt`，启动脚本使用完整固定版本清单 `requirements.lock` 安装。数据库 schema 变更使用 `python -m alembic revision --autogenerate -m "描述"`，然后执行 `python -m alembic upgrade head`。测试运行：`python -m pytest`。

MySQL 集成测试请把 `TEST_DATABASE_URL` 指向独立数据库，数据库名必须包含 `test`（例如 `undergraduate_migration_test`）。先运行 `python init_db.py` 创建测试库并执行 Alembic 迁移，再运行测试。应用和初始化命令都会拒绝将此变量指向 `undergraduate` 或名称不含 `test` 的库；测试会重建所指向的测试库表。未设置该变量时，测试默认使用本地 SQLite 文件。
