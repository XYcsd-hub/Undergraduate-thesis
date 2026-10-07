import hashlib
from argon2 import PasswordHasher
from fastapi import Depends, Header
from sqlalchemy.orm import Session
from core.database import get_db
from core.errors import fail
from core.clock import now
from core.serialization import serialize
from modules.accounts.models import Account, AuthSession

ph = PasswordHasher()

def user_object(user):
    return {key: value for key, value in serialize(user).items() if key in {"id", "username", "name", "role", "createTime"}}

def bearer_user(authorization, db):
    if not authorization or not authorization.lower().startswith("bearer "):
        return None
    digest = hashlib.sha256(authorization[7:].encode()).hexdigest()
    session = db.query(AuthSession).filter(AuthSession.tokenHash == digest, AuthSession.revoked.is_(False), AuthSession.expiresAt > now()).first()
    return db.get(Account, session.accountId) if session else None

def current_user(authorization: str | None = Header(default=None), db: Session = Depends(get_db)):
    user = bearer_user(authorization, db)
    if user is None:
        fail(401, "登录已失效，请重新登录")
    return user

def admin_user(user: Account = Depends(current_user)):
    if user.role != "admin":
        fail(403, "无权执行此操作")
    return user
