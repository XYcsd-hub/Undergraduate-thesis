"""Server-side accounts and revocable, expiring sessions."""
import hashlib
import secrets
from datetime import timedelta
from typing import Annotated, Literal

from argon2 import PasswordHasher
from argon2.exceptions import VerificationError
from fastapi import APIRouter, Depends, Header
from pydantic import BaseModel, ConfigDict, Field, StringConstraints
from sqlalchemy import or_
from sqlalchemy.orm import Session

from config import SESSION_HOURS
from db import get_db
from domain import fail, now, serialize
from models import Account, Accident, AuthSession, Violation
from services import get_row, lock_business

router = APIRouter()
ph = PasswordHasher()
Username = Annotated[str, StringConstraints(strip_whitespace=True, min_length=3, max_length=20)]
Password = Annotated[str, StringConstraints(min_length=6, max_length=128)]
DisplayName = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=100)]


class Input(BaseModel):
    model_config = ConfigDict(extra="forbid")


class Login(Input):
    username: Username
    password: Annotated[str, StringConstraints(min_length=1, max_length=128)]


class Register(Input):
    username: Username
    password: Password
    name: DisplayName | None = None


class AccountCreate(Register):
    role: Literal["admin", "user"] = "user"


class AccountUpdate(Input):
    name: DisplayName = Field(default=None)
    role: Literal["admin", "user"] = Field(default=None)
    password: Password | Literal[""] = ""


class PasswordChange(Input):
    oldPassword: Annotated[str, StringConstraints(min_length=1, max_length=128)]
    newPassword: Password


def wrap(data=None, message="操作成功", success=True):
    return {"success": success, "message": message, "data": data,
            "timestamp": now().isoformat() + "+08:00"}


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
    for model in (Accident, Violation):
        db.query(model).filter_by(reporterAccountId=id).update({"reporterAccountId": None})
    db.query(AuthSession).filter_by(accountId=id).delete()
    db.delete(account)
    db.commit()
    return wrap(None, "账号删除成功")
