"""Reusable HTTP adapters; module policies own permissions and business behavior."""
from fastapi import Depends
from sqlalchemy.orm import Session
from core.database import get_db
from core.errors import fail
from modules.accounts.models import Account
from modules.accounts.dependencies import current_user, admin_user
from application.catalog import RESOURCE_POLICIES
from application.contracts import CREATE_SCHEMAS, UPDATE_SCHEMAS, validate_enum
from application.records import render_row, scoped_query, create_record, update_record, delete_record
from web.responses import wrap

def read_access(resource):
    return current_user if RESOURCE_POLICIES[resource].readable else admin_user

def saved(db, row, message):
    db.commit()
    db.refresh(row)
    return wrap(render_row(db, row), message)

def register_collection(router, resource, model):
    base = "/api/" + resource
    create_schema = CREATE_SCHEMAS[model]
    create_access = current_user if RESOURCE_POLICIES[resource].reportable else admin_user

    @router.get(base)
    def list_items(db: Session = Depends(get_db), user: Account = Depends(read_access(resource))):
        return wrap([render_row(db, row) for row in scoped_query(db, model, user).order_by(model.id)])

    @router.get(base + "/{id:int}")
    def get_item(id: int, db: Session = Depends(get_db), user: Account = Depends(read_access(resource))):
        row = scoped_query(db, model, user).filter(model.id == id).first()
        if row is None:
            fail(404, "记录不存在")
        return wrap(render_row(db, row))

    @router.post(base)
    def create_item(data: create_schema, db: Session = Depends(get_db), user: Account = Depends(create_access)):
        row = create_record(db, model, data.model_dump(exclude_unset=True), user)
        return saved(db, row, "创建成功")

    if model in UPDATE_SCHEMAS:
        update_schema = UPDATE_SCHEMAS[model]

        @router.put(base + "/{id:int}")
        def update_item(id: int, data: update_schema, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
            row = update_record(db, model, id, data.model_dump(exclude_unset=True), user)
            return saved(db, row, "更新成功")

    @router.delete(base + "/{id:int}")
    def delete_item(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
        delete_record(db, model, id, user)
        db.commit()
        return wrap(None, "删除成功")

def register_filter(router, resource, model, suffix, field):
    @router.get(f"/api/{resource}/{suffix}/{{value}}")
    def handler(value: str, db: Session = Depends(get_db), user: Account = Depends(read_access(resource))):
        if field.endswith("Id"):
            try:
                value = int(value)
                if value <= 0:
                    raise ValueError()
            except ValueError:
                fail(400, "请求参数错误")
        if field in ("status", "type", "healthStatus"):
            value = value.upper()
            validate_enum(model, field, value)
        rows = scoped_query(db, model, user).filter(getattr(model, field) == value).order_by(model.id).all()
        if suffix in ("number", "code", "employee"):
            if not rows:
                fail(404, "记录不存在")
            return wrap(render_row(db, rows[0]))
        return wrap([render_row(db, r) for r in rows])
