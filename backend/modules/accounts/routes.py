"""Authentication/account HTTP adapter; it does not import asset routers."""
import hashlib
import secrets
from datetime import timedelta
from argon2.exceptions import VerificationError
from fastapi import APIRouter, Depends, Header
from sqlalchemy import or_
from sqlalchemy.orm import Session
from core.config import SESSION_HOURS
from core.database import get_db
from core.errors import fail
from core.clock import now
from core.transactions import get_row, lock_business
from web.responses import wrap
from modules.accounts.models import Account, AuthSession
from modules.accounts.schemas import Login, Register, AccountCreate, AccountUpdate, PasswordChange
from modules.accounts.dependencies import ph, user_object, current_user, admin_user
from application.relations import detach_reporter

router = APIRouter()

@router.post("/api/auth/login")
def login(data: Login, db: Session = Depends(get_db)):
    # Password verification and session creation share the account-write lock.
    # A concurrent password change must revoke this login's token after it commits.
    lock_business(db, require_admin=False)
    user = db.query(Account).filter_by(username=data.username).first()
    try:
        valid = bool(user and ph.verify(user.passwordHash, data.password))
    except (VerificationError, TypeError):
        valid = False
    if not valid:
        fail(401, "用户名或密码错误")
    timestamp = now()
    db.query(AuthSession).filter(or_(AuthSession.revoked.is_(True), AuthSession.expiresAt <= timestamp, AuthSession.expiresAt.is_(None))).delete(synchronize_session=False)
    token = secrets.token_urlsafe(48)
    db.add(AuthSession(accountId=user.id, tokenHash=hashlib.sha256(token.encode()).hexdigest(),
                       createTime=timestamp, expiresAt=timestamp + timedelta(hours=SESSION_HOURS), revoked=False))
    db.commit()
    return wrap({"token": token, "user": user_object(user)}, "登录成功")

@router.post("/api/auth/register")
def register(data: Register, db: Session = Depends(get_db)):
    lock_business(db, require_admin=False)
    if db.query(Account).filter_by(username=data.username).first():
        fail(409, "用户名已存在")
    user = Account(username=data.username, passwordHash=ph.hash(data.password), name=data.name or data.username,
                   role="user", createTime=now())
    db.add(user)
    db.commit()
    return wrap(user_object(user), "注册成功")

@router.get("/api/auth/me")
def me(user: Account = Depends(current_user)):
    return wrap(user_object(user))

@router.post("/api/auth/logout")
def logout(authorization: str | None = Header(default=None), db: Session = Depends(get_db), user: Account = Depends(current_user)):
    digest = hashlib.sha256(authorization[7:].encode()).hexdigest()
    db.query(AuthSession).filter_by(tokenHash=digest, accountId=user.id).update({"revoked": True})
    db.commit()
    return wrap(None, "退出登录成功")

@router.put("/api/auth/password")
def change_password(data: PasswordChange, authorization: str | None = Header(default=None), db: Session = Depends(get_db), user: Account = Depends(current_user)):
    lock_business(db, user, require_admin=False)
    try:
        valid = ph.verify(user.passwordHash, data.oldPassword)
    except (VerificationError, TypeError):
        valid = False
    if not valid:
        fail(400, "原密码错误")
    user.passwordHash = ph.hash(data.newPassword)
    digest = hashlib.sha256(authorization[7:].encode()).hexdigest()
    db.query(AuthSession).filter(AuthSession.accountId == user.id, AuthSession.tokenHash != digest).update({"revoked": True})
    db.commit()
    return wrap(None, "密码修改成功")

@router.get("/api/accounts")
def accounts(db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return wrap([user_object(a) for a in db.query(Account).order_by(Account.id)])

@router.post("/api/accounts")
def account_create(data: AccountCreate, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    lock_business(db, user)
    if db.query(Account).filter_by(username=data.username).first():
        fail(409, "用户名已存在")
    account = Account(username=data.username, passwordHash=ph.hash(data.password), role=data.role,
                      name=data.name or data.username, createTime=now())
    db.add(account)
    db.commit()
    return wrap(user_object(account), "账号创建成功")

def protect_last_admin(db, account):
    if account.role == "admin" and not db.query(Account).filter(Account.role == "admin", Account.id != account.id).first():
        fail(409, "必须保留至少一个管理员账号")

@router.put("/api/accounts/{id}")
def account_update(id: int, data: AccountUpdate, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    lock_business(db, user)
    account = get_row(db, Account, id, "账号不存在")
    values = data.model_dump(exclude_unset=True)
    if "role" in values and values["role"] != "admin":
        protect_last_admin(db, account)
    for field in ("name", "role"):
        if field in values:
            setattr(account, field, values[field])
    if values.get("password"):
        account.passwordHash = ph.hash(values["password"])
        db.query(AuthSession).filter_by(accountId=id).update({"revoked": True})
    db.commit()
    return wrap(user_object(account), "账号更新成功")

@router.delete("/api/accounts/{id}")
def account_delete(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    lock_business(db, user)
    account = get_row(db, Account, id, "账号不存在")
    protect_last_admin(db, account)
    detach_reporter(db, id)
    db.query(AuthSession).filter_by(accountId=id).delete()
    db.delete(account)
    db.commit()
    return wrap(None, "账号删除成功")
