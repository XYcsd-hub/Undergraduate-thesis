"""operations HTTP adapter."""
from fastapi import APIRouter, Depends, Query
from sqlalchemy import func
from sqlalchemy.orm import Session
from core.database import get_db
from core.errors import fail
from core.clock import now, parse_range
from core.serialization import serialize
from core.transactions import get_row, lock_business
from modules.accounts.dependencies import admin_user
from application.contracts import validate_enum
from web.crud import saved, register_collection, register_filter
from web.responses import wrap
from modules.accounts.models import Account
from modules.operations.models import Personnel, WorkOrder
from modules.operations.service import ACTIVE, assign_order, transition_order

router = APIRouter()

register_collection(router, 'work-orders', WorkOrder)
register_filter(router, 'work-orders', WorkOrder, 'number', 'orderNumber')
register_filter(router, 'work-orders', WorkOrder, 'status', 'status')
register_filter(router, 'work-orders', WorkOrder, 'type', 'type')
register_filter(router, 'work-orders', WorkOrder, 'personnel', 'personnelId')
register_collection(router, 'personnel', Personnel)
register_filter(router, 'personnel', Personnel, 'employee', 'employeeNumber')
register_filter(router, 'personnel', Personnel, 'status', 'status')
register_filter(router, 'personnel', Personnel, 'area', 'operationArea')

@router.get("/api/work-orders/date-range")
def work_order_dates(start: str, end: str, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    a, b = parse_range(start, end)
    return wrap([serialize(r) for r in db.query(WorkOrder).filter(WorkOrder.createTime.between(a, b))])

@router.get("/api/work-orders/statistics")
def work_order_stats(db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return wrap(dict(db.query(WorkOrder.type, func.count(WorkOrder.id)).group_by(WorkOrder.type).all()))

@router.post("/api/work-orders/{id:int}/assign")
def assign(id: int, personnelId: int = Query(..., gt=0), db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return saved(db, assign_order(db, id, personnelId, user), "工单派发成功")

@router.post("/api/work-orders/{id:int}/accept")
def accept(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return saved(db, transition_order(db, id, "accept", user), "工单已接单")

@router.post("/api/work-orders/{id:int}/start")
def start_order(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return saved(db, transition_order(db, id, "start", user), "工单已开始执行")

@router.post("/api/work-orders/{id:int}/complete")
def complete(id: int, evaluation: str | None = Query(None, max_length=10000), rating: int | None = Query(None, ge=1, le=5),
             db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return saved(db, transition_order(db, id, "complete", user, evaluation=evaluation, rating=rating), "工单已完成")

@router.post("/api/work-orders/{id:int}/exception")
def exception_order(id: int, reason: str = Query(..., min_length=1, max_length=10000),
                    db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    if not reason.strip():
        fail(400, "请填写异常原因")
    return saved(db, transition_order(db, id, "exception", user, reason=reason.strip()), "异常处理成功")

@router.post("/api/work-orders/{id:int}/cancel")
def cancel_order(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return saved(db, transition_order(db, id, "cancel", user), "工单已取消")

@router.get("/api/personnel/available/{area}")
def available_personnel(area: str, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    occupied = db.query(WorkOrder.personnelId).filter(WorkOrder.status.in_(ACTIVE), WorkOrder.personnelId.isnot(None))
    return wrap([serialize(p) for p in db.query(Personnel).filter(Personnel.operationArea == area, Personnel.status == "AVAILABLE", ~Personnel.id.in_(occupied))])

@router.get("/api/personnel/statistics")
def personnel_stats(db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return wrap(dict(db.query(Personnel.status, func.count(Personnel.id)).group_by(Personnel.status).all()))

@router.put("/api/personnel/{id:int}/status")
def personnel_status(id: int, status: str, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    lock_business(db, user)
    validate_enum(Personnel, "status", status.upper())
    person = get_row(db, Personnel, id, "人员不存在")
    occupied = db.query(WorkOrder).filter(WorkOrder.personnelId == id, WorkOrder.status.in_(ACTIVE)).first()
    if occupied and status.upper() != "BUSY":
        fail(409, "人员仍有活动工单，不能更改忙碌状态")
    if not occupied and status.upper() == "BUSY":
        fail(409, "忙碌状态由工单分配自动设置")
    person.status, person.updateTime = status.upper(), now()
    return saved(db, person, "状态更新成功")
