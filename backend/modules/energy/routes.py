"""energy HTTP adapter."""
from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session
from core.database import get_db
from core.clock import now
from core.serialization import serialize
from core.transactions import get_row, lock_business
from modules.accounts.dependencies import admin_user
from application.contracts import validate_enum
from web.crud import saved, register_collection, register_filter
from web.responses import wrap
from modules.accounts.models import Account
from modules.energy.models import Battery, BatteryStation
from modules.energy.service import move_battery, record_charge, station_inventory

router = APIRouter()

register_collection(router, 'batteries', Battery)
register_filter(router, 'batteries', Battery, 'number', 'batteryNumber')
register_filter(router, 'batteries', Battery, 'health', 'healthStatus')
register_filter(router, 'batteries', Battery, 'station', 'stationId')
register_collection(router, 'stations', BatteryStation)
register_filter(router, 'stations', BatteryStation, 'code', 'stationCode')
register_filter(router, 'stations', BatteryStation, 'status', 'status')

@router.get("/api/batteries/low-health")
def low_health(threshold: float = Query(50, ge=0, le=100), db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return wrap([serialize(b) for b in db.query(Battery).filter(Battery.healthPercentage < threshold)])

@router.get("/api/batteries/statistics")
def battery_stats(db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return wrap({s: db.query(Battery).filter_by(healthStatus=s).count() for s in ("GOOD", "FAIR", "POOR", "CRITICAL")})

@router.post("/api/batteries/{id:int}/charge-cycle")
def charge_cycle(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return saved(db, record_charge(db, id, user), "充电周期已记录")

@router.post("/api/batteries/{id:int}/swap-to-vehicle")
def swap_vehicle(id: int, vehicleId: int = Query(..., gt=0), db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return saved(db, move_battery(db, id, "vehicle", vehicleId, user), "电池已换至车辆")

@router.post("/api/batteries/{id:int}/swap-to-station")
def swap_station(id: int, stationId: int = Query(..., gt=0), db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return saved(db, move_battery(db, id, "station", stationId, user), "电池已换至电站")

@router.get("/api/stations/{id:int}/statistics")
def station_stats(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    station = get_row(db, BatteryStation, id, "换电站不存在")
    batteries = db.query(Battery).filter_by(stationId=id).all()
    return wrap({"stationName": station.stationName, **station_inventory(db, station),
                 "batteryList": [serialize(b) for b in batteries],
                 "goodBatteries": sum(b.healthStatus == "GOOD" for b in batteries),
                 "poorBatteries": sum(b.healthStatus in ("POOR", "CRITICAL") for b in batteries)})

@router.put("/api/stations/{id:int}/status")
def station_status(id: int, status: str, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    lock_business(db, user)
    validate_enum(BatteryStation, "status", status.upper())
    station = get_row(db, BatteryStation, id, "换电站不存在")
    station.status, station.updateTime = status.upper(), now()
    return saved(db, station, "状态更新成功")
