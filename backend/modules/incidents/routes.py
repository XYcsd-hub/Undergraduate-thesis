"""incidents HTTP adapter."""
from fastapi import APIRouter, Depends, Query
from sqlalchemy import func
from sqlalchemy.orm import Session
from core.database import get_db
from core.errors import fail
from core.clock import now, parse_range
from core.serialization import serialize
from core.transactions import get_row, lock_business
from modules.accounts.dependencies import current_user, admin_user
from application.contracts import validate_enum
from application.records import scoped_query
from web.crud import saved, register_collection, register_filter
from web.responses import wrap
from modules.accounts.models import Account
from modules.incidents.models import Accident, Violation
from modules.operations.models import WorkOrder

router = APIRouter()

register_collection(router, 'violations', Violation)
register_filter(router, 'violations', Violation, 'number', 'violationNumber')
register_filter(router, 'violations', Violation, 'status', 'status')
register_filter(router, 'violations', Violation, 'type', 'type')
register_filter(router, 'violations', Violation, 'vehicle', 'vehicleId')
register_collection(router, 'accidents', Accident)
register_filter(router, 'accidents', Accident, 'number', 'accidentNumber')
register_filter(router, 'accidents', Accident, 'status', 'status')
register_filter(router, 'accidents', Accident, 'vehicle', 'vehicleId')

def register_event_queries(resource, model, time_field):
    @router.get(f"/api/{resource}/date-range")
    def dates(start: str, end: str, db: Session = Depends(get_db), user: Account = Depends(current_user)):
        a, b = parse_range(start, end)
        return wrap([serialize(r) for r in scoped_query(db, model, user).filter(getattr(model, time_field).between(a, b))])

    @router.get(f"/api/{resource}/statistics")
    def stats(db: Session = Depends(get_db), user: Account = Depends(current_user)):
        return wrap(dict(scoped_query(db, model, user).with_entities(model.type, func.count(model.id)).group_by(model.type).all()))

    @router.put(f"/api/{resource}/{{id:int}}/status")
    def status(id: int, status: str, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
        lock_business(db, user)
        validate_enum(model, "status", status.upper())
        row = get_row(db, model, id)
        row.status, row.updateTime = status.upper(), now()
        return saved(db, row, "状态更新成功")

register_event_queries("violations", Violation, "violationTime")
register_event_queries("accidents", Accident, "accidentTime")

@router.post("/api/violations/{id:int}/handle")
def violation_handle(id: int, handlingResult: str = Query(..., min_length=1, max_length=10000),
                     workOrderId: int | None = Query(None, gt=0), db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    lock_business(db, user)
    if not handlingResult.strip():
        fail(400, "请填写处理结果")
    row = get_row(db, Violation, id, "违规不存在")
    if workOrderId:
        order = get_row(db, WorkOrder, workOrderId, "工单不存在")
        if order.vehicleId != row.vehicleId:
            fail(400, "工单与违规车辆不一致")
        row.workOrderId, row.workOrderNumber = order.id, order.orderNumber
    row.status, row.handlingResult, row.updateTime = "RESOLVED", handlingResult.strip(), now()
    return saved(db, row, "违规处理成功")
