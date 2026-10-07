"""fleet HTTP adapter."""
from fastapi import APIRouter, Depends, Query
from sqlalchemy import func
from sqlalchemy.orm import Session
from core.database import get_db
from core.errors import fail
from core.clock import now
from core.serialization import serialize
from core.transactions import get_row, lock_business
from modules.accounts.dependencies import current_user, admin_user
from application.contracts import validate_enum
from application.records import update_record
from web.crud import saved, register_collection, register_filter
from web.responses import wrap
from modules.accounts.models import Account
from modules.fleet.models import ParkingLot, StatusLog, Vehicle

router = APIRouter()

register_collection(router, 'vehicles', Vehicle)
register_filter(router, 'vehicles', Vehicle, 'number', 'vehicleNumber')
register_filter(router, 'vehicles', Vehicle, 'status', 'status')
register_filter(router, 'vehicles', Vehicle, 'area', 'parkingLotId')
register_collection(router, 'parking-lots', ParkingLot)

@router.get("/api/vehicles/low-battery")
def low_battery(level: int = Query(20, ge=0, le=100), db: Session = Depends(get_db), user: Account = Depends(current_user)):
    return wrap([serialize(v) for v in db.query(Vehicle).filter(Vehicle.batteryLevel < level, Vehicle.status == "IN_USE").order_by(Vehicle.id)])

@router.get("/api/vehicles/statistics")
def vehicle_stats(db: Session = Depends(get_db), user: Account = Depends(current_user)):
    return wrap({str(k): v for k, v in db.query(Vehicle.parkingLotId, func.count(Vehicle.id)).group_by(Vehicle.parkingLotId)})

@router.get("/api/vehicles/{id:int}/history")
def vehicle_history(id: int, db: Session = Depends(get_db), user: Account = Depends(current_user)):
    get_row(db, Vehicle, id, "车辆不存在")
    return wrap([serialize(r) for r in db.query(StatusLog).filter_by(entityType="VEHICLE", entityId=id).order_by(StatusLog.changeTime.desc())])

@router.get("/api/vehicles/history/{vehicleNumber}")
def vehicle_history_number(vehicleNumber: str, db: Session = Depends(get_db), user: Account = Depends(current_user)):
    vehicle = db.query(Vehicle).filter_by(vehicleNumber=vehicleNumber).first()
    if not vehicle:
        fail(404, "车辆不存在")
    return vehicle_history(vehicle.id, db, user)

@router.put("/api/vehicles/{id:int}/status")
def vehicle_status(id: int, status: str, reason: str | None = Query(None, max_length=10000), operator: str | None = None,
                   db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    lock_business(db, user)
    validate_enum(Vehicle, "status", status.upper())
    vehicle = get_row(db, Vehicle, id, "车辆不存在")
    if vehicle.status != status.upper():
        db.add(StatusLog(entityType="VEHICLE", entityId=id, vehicleNumber=vehicle.vehicleNumber,
                         oldStatus=vehicle.status, newStatus=status.upper(), changeReason=reason,
                         operator=user.username, changeTime=now(), createTime=now()))
        vehicle.status, vehicle.updateTime = status.upper(), now()
    return saved(db, vehicle, "状态更新成功")

@router.put("/api/vehicles/{id:int}/location")
def vehicle_location(id: int, latitude: float = Query(..., ge=-90, le=90, allow_inf_nan=False),
                     longitude: float = Query(..., ge=-180, le=180, allow_inf_nan=False),
                     batteryLevel: int | None = Query(None, ge=0, le=100),
                     db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    data = {"latitude": latitude, "longitude": longitude}
    if batteryLevel is not None:
        data["batteryLevel"] = batteryLevel
    return saved(db, update_record(db, Vehicle, id, data, user), "位置更新成功")
