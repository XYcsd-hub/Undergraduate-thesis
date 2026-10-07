from contextlib import asynccontextmanager
from core.database import check_schema_current

@asynccontextmanager
async def lifespan(app):
    try:
        check_schema_current()
    except RuntimeError:
        raise
    except Exception:
        raise RuntimeError("数据库连接或版本检查失败，请检查本机配置与迁移状态") from None
    yield
