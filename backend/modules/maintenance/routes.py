"""maintenance HTTP adapter."""
from datetime import timedelta
from fastapi import APIRouter, Depends
from sqlalchemy import func, or_
from sqlalchemy.orm import Session
from core.database import get_db
from core.clock import now, parse_range
from core.serialization import serialize
from modules.accounts.dependencies import admin_user
from application.records import create_record
from web.crud import saved, register_collection, register_filter
from web.responses import wrap
from modules.accounts.models import Account
from modules.maintenance.models import Maintenance
from integrations.diagnosis.client import diagnose

router = APIRouter()

register_collection(router, 'maintenance', Maintenance)
register_filter(router, 'maintenance', Maintenance, 'type', 'type')

@router.get("/api/maintenance/date-range")
def maintenance_dates(start: str, end: str, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    a, b = parse_range(start, end)
    return wrap([serialize(r) for r in db.query(Maintenance).filter(Maintenance.maintenanceDate.between(a, b))])

@router.get("/api/maintenance/upcoming")
def maintenance_upcoming(db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    # Rank all records before applying the due-date filter: a newer record with
    # no next date also replaces the older maintenance reminder.
    latest = db.query(
        Maintenance.id.label("recordId"),
        func.row_number().over(
            partition_by=Maintenance.vehicleId,
            order_by=(Maintenance.maintenanceDate.desc(), Maintenance.id.desc()),
        ).label("position"),
    ).subquery()
    rows = db.query(Maintenance).join(latest, latest.c.recordId == Maintenance.id).filter(
        # Unresolved legacy records cannot be grouped as one fictitious vehicle.
        or_(Maintenance.vehicleId.is_(None), latest.c.position == 1),
        Maintenance.nextMaintenanceDate <= now() + timedelta(days=7),
    ).order_by(Maintenance.nextMaintenanceDate, Maintenance.id)
    return wrap([serialize(row) for row in rows])

@router.get("/api/maintenance/vehicle/{vehicleId}")
def maintenance_by_vehicle(vehicleId: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return wrap([serialize(r) for r in db.query(Maintenance).filter_by(vehicleId=vehicleId).order_by(Maintenance.maintenanceDate.desc())])

@router.post("/api/maintenance/schedule")
def schedule_maintenance(vehicleId: int, type: str, scheduledDate: str, description: str | None = None,
                         db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    data = {"vehicleId": vehicleId, "type": type.upper(), "maintenanceDate": scheduledDate, "description": description}
    return saved(db, create_record(db, Maintenance, data, user), "维保已安排")

@router.post("/api/maintenance/diagnose")
def maintenance_diagnose(data:dict|None=None,u:Account=Depends(admin_user)):
 if not data:return wrap(None,"故障描述不能为空",False)
 result,error=diagnose(data.get("description"))
 return wrap(result,"操作成功") if not error else wrap(None,error,False)
