from core.errors import fail
from core.models import SystemSetting

def lock_business(db, user=None, require_admin=True):
    # A single DB-backed write lock is intentional for this small local demo.
    # Unlike a Python lock, it also protects two server processes and transactions.
    lock = db.query(SystemSetting).filter_by(settingKey="business_write_lock").with_for_update().first()
    if lock is None:
        fail(503, "数据库尚未初始化，请先运行数据库迁移")
    if user is not None:
        db.refresh(user)
        if require_admin and user.role != "admin":
            fail(403, "无权执行此操作")

def get_row(db, model, id, message="记录不存在"):
    row = db.get(model, id)
    if row is None:
        fail(404, message)
    return row
