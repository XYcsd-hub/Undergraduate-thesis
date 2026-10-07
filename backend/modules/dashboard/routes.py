"""dashboard HTTP adapter."""
from fastapi import APIRouter, Depends, Query
from sqlalchemy import func
from sqlalchemy.orm import Session
from core.database import get_db
from core.errors import fail
from core.clock import now, parse_range
from core.transactions import get_row
from modules.accounts.dependencies import admin_user
from web.responses import wrap
from modules.accounts.models import Account
from modules.fleet.models import ParkingLot, Vehicle
from modules.incidents.models import Accident, Violation
from modules.operations.models import WorkOrder

router = APIRouter()


@router.get("/api/dashboard/stats")
def dashboard_stats(db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    timestamp = now()
    today = timestamp.replace(hour=0, minute=0, second=0, microsecond=0)
    statuses = {label: db.query(Vehicle).filter_by(status=key).count() for key, label in
                (("IN_USE", "在用"), ("MAINTENANCE", "运维"), ("FAULT", "故障"), ("SCRAPPED", "报废"))}
    lots = {lot.id: lot.name for lot in db.query(ParkingLot)}
    area = {}
    for key, count in db.query(Vehicle.parkingLotId, func.count(Vehicle.id)).group_by(Vehicle.parkingLotId):
        label = f"{lots[key]} (#{key})" if key in lots else "未分配停车点"
        area[label] = area.get(label, 0) + count
    order_types = {label: db.query(WorkOrder).filter_by(type=key).count() for key, label in
                   (("DISPATCH", "调度"), ("BATTERY_SWAP", "换电"), ("MAINTENANCE", "维保"), ("VIOLATION", "违规处理"), ("REPAIR", "维修"), ("INSPECTION", "年检"))}
    violation_types = {label: db.query(Violation).filter_by(type=key).count() for key, label in
                       (("ILLEGAL_PARKING", "违规停车"), ("SPEEDING", "超速行驶"), ("WRONG_AREA", "区域外行驶"), ("RUSHING_RED_LIGHT", "闯红灯"), ("TRESPASSING", "闯入禁区"))}
    return wrap({"totalVehicles": db.query(Vehicle).count(), "onlineVehicles": statuses["在用"],
                 "lowBatteryVehicles": db.query(Vehicle).filter(Vehicle.batteryLevel <= 20).count(),
                 "activeWorkOrders": db.query(WorkOrder).filter(WorkOrder.status.in_(("ACCEPTED", "EXECUTING"))).count(),
                 "pendingWorkOrders": db.query(WorkOrder).filter(WorkOrder.status.in_(("PENDING", "ASSIGNED"))).count(),
                 "completedWorkOrdersToday": db.query(WorkOrder).filter(WorkOrder.status == "COMPLETED", WorkOrder.completedTime.between(today, timestamp)).count(),
                 "totalBatterySwaps": db.query(WorkOrder).filter_by(type="BATTERY_SWAP", status="COMPLETED").count(),
                 "violationCount": db.query(Violation).count(), "accidentCount": db.query(Accident).count(),
                 "vehiclesByStatus": statuses, "vehiclesByArea": area, "workOrdersByType": order_types, "violationsByType": violation_types})

def area_vehicles(db, area):
    try:
        id = int(area)
        if id <= 0:
            raise ValueError()
    except ValueError:
        fail(400, "区域必须为停车点ID")
    get_row(db, ParkingLot, id, "停车点不存在")
    return db.query(Vehicle).filter_by(parkingLotId=id).all()

@router.get("/api/dashboard/area/{area}")
def area_analysis(area: str, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    rows = area_vehicles(db, area)
    return wrap({"totalVehicles": len(rows), "inUseVehicles": sum(v.status == "IN_USE" for v in rows),
                 "avgBatteryLevel": sum(v.batteryLevel or 0 for v in rows)/len(rows) if rows else 0})

@router.get("/api/dashboard/time-analysis")
def time_analysis(start: str, end: str, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    a, b = parse_range(start, end)
    created = db.query(WorkOrder).filter(WorkOrder.createTime.between(a, b)).count()
    completed = db.query(WorkOrder).filter(WorkOrder.status == "COMPLETED", WorkOrder.completedTime.between(a, b)).all()
    durations = [(r.completedTime-r.assignedTime).total_seconds()/60 for r in completed if r.assignedTime and r.completedTime >= r.assignedTime]
    return wrap({"totalWorkOrders": created, "completedWorkOrders": len(completed),
                 "avgCompletionTime": sum(durations)/len(durations) if durations else 0,
                 "totalViolations": db.query(Violation).filter(Violation.violationTime.between(a, b)).count()})

@router.get("/api/dashboard/predict")
def predict(area: str, hoursAhead: int = Query(2, ge=1, le=24), db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    rows = area_vehicles(db, area)
    low = sum((v.batteryLevel or 0) < 30 for v in rows)
    current = len(rows)*0.8
    recommendation = "区域暂无车辆，缺少估算依据" if not rows else "建议调配更多满电车辆" if low > len(rows)*0.3 else "按当前规则估算车辆数量充足"
    return wrap({"area": area, "hoursAhead": hoursAhead, "currentDemand": current,
                 "predictedDemand": current*(1+hoursAhead*0.05), "lowBatteryCount": low,
                 "method": "规则估算", "basis": "当前车辆数 × 0.8 × (1 + 预测小时数 × 0.05)，未使用历史需求模型",
                 "recommendation": recommendation})
