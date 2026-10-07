"""Explicit first-administrator provisioning; never called during app startup."""
import argparse
from datetime import datetime, timedelta, timezone
from getpass import getpass
import os
from argon2 import PasswordHasher
from db import SessionLocal, check_schema_current
from models import Account, SystemSetting

def create_initial_admin(password=None, username="admin", name="管理员"):
    check_schema_current()
    username = username.strip()
    if not 3 <= len(username) <= 20 or not name.strip() or len(name) > 100:
        raise ValueError("管理员用户名须为 3-20 位，姓名须为 1-100 位")
    password = password if password is not None else (os.getenv("BOOTSTRAP_ADMIN_PASSWORD") or None)
    if password is None:
        password = getpass("首次管理员密码（至少 8 位）：")
        if password != getpass("再次输入密码："):
            raise ValueError("两次密码不一致")
    if not isinstance(password, str) or not 8 <= len(password) <= 128 or password in {"12345678", "password", "admin123"}:
        raise ValueError("管理员密码须为 8-128 位，不能使用常见默认密码")
    password_hash = PasswordHasher().hash(password)
    with SessionLocal.begin() as db:
        db.query(SystemSetting).filter_by(settingKey="business_write_lock").with_for_update().one()
        if db.query(Account).filter_by(role="admin").first():
            raise ValueError("管理员已经存在，首次初始化不会覆盖现有账号")
        if db.query(Account).filter_by(username=username).first():
            raise ValueError("用户名已存在，请选择新的首次管理员用户名")
        db.add(Account(username=username, name=name.strip(), role="admin", passwordHash=password_hash, createTime=datetime.now(timezone(timedelta(hours=8))).replace(tzinfo=None)))
    return username

def main():
    parser = argparse.ArgumentParser(description="显式创建首个管理员，不创建任何默认使用者")
    parser.add_argument("--username", default="admin")
    parser.add_argument("--name", default="管理员")
    args = parser.parse_args()
    try:
        create_initial_admin(username=args.username, name=args.name)
    except (ValueError, RuntimeError) as exc:
        parser.exit(1, str(exc) + "\n")
    except Exception:
        parser.exit(1, "管理员初始化失败，请检查本机数据库与迁移配置；不会输出密码或连接信息\n")
    print("首次管理员已创建；密码不会被显示或保存到配置文件")

if __name__ == "__main__":
    main()
