"""Business HTTP routes, with explicit authorization and transactional services."""
from datetime import timedelta

from fastapi import APIRouter, Depends, Query
from sqlalchemy import func, or_
from sqlalchemy.orm import Session

from auth import admin_user, current_user, wrap
from db import get_db
from domain import (
    CREATE_SCHEMAS, UPDATE_SCHEMAS, contains_point, fail, now, parse_range,
    serialize, validate_enum,
)
from models import *
from services import (
    ACTIVE, assign_order, create_record, delete_record, get_row, lock_business,
    move_battery, record_charge, scoped_query, station_inventory, transition_order,
    update_record,
)

router = APIRouter()
READABLE = {"vehicles", "parking-lots", "stations", "violations", "accidents"}


def read_access(resource):
    return current_user if resource in READABLE else admin_user


def render_row(db, row):
    result = serialize(row)
    if isinstance(row, ParkingLot):
        result["occupiedSpaces"] = db.query(Vehicle).filter_by(parkingLotId=row.id).count()
    if isinstance(row, BatteryStation):
        result.update(station_inventory(db, row))
    return result


def saved(db, row, message):
    db.commit()
    db.refresh(row)
    return wrap(render_row(db, row), message)


def register_collection(resource, model):
    base = "/api/" + resource
    create_schema = CREATE_SCHEMAS[model]
    create_access = current_user if model in (Accident, Violation) else admin_user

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


for resource, model in MODELS.items():
    register_collection(resource, model)


def register_filter(resource, model, suffix, field):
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


FILTERS = {
    "vehicles": {"number": "vehicleNumber", "status": "status", "area": "parkingLotId"},
    "work-orders": {"number": "orderNumber", "status": "status", "type": "type", "personnel": "personnelId"},
    "batteries": {"number": "batteryNumber", "health": "healthStatus", "station": "stationId"},
    "stations": {"code": "stationCode", "status": "status"},
    "personnel": {"employee": "employeeNumber", "status": "status", "area": "operationArea"},
    "geofences": {"type": "type"},
    "violations": {"number": "violationNumber", "status": "status", "type": "type", "vehicle": "vehicleId"},
    "accidents": {"number": "accidentNumber", "status": "status", "vehicle": "vehicleId"},
    "maintenance": {"type": "type"},
}
for resource, fields in FILTERS.items():
    for suffix, field in fields.items():
        register_filter(resource, MODELS[resource], suffix, field)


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


@router.get("/api/geofences/search")
def geofence_search(name: str = Query(..., min_length=1, max_length=255), db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return wrap([serialize(g) for g in db.query(Geofence).filter(Geofence.name.contains(name))])


@router.get("/api/geofences/check-point")
def check_point(latitude: float = Query(..., ge=-90, le=90), longitude: float = Query(..., ge=-180, le=180),
                db: Session = Depends(get_db), user: Account = Depends(current_user)):
    return wrap([serialize(g) for g in db.query(Geofence) if contains_point(g, latitude, longitude)])


@router.get("/api/geofences/parking-violation")
def parking_violation(latitude: float = Query(..., ge=-90, le=90), longitude: float = Query(..., ge=-180, le=180),
                      db: Session = Depends(get_db), user: Account = Depends(current_user)):
    bad = any(contains_point(g, latitude, longitude) for g in db.query(Geofence).filter_by(type="PARKING_FORBIDDEN"))
    return wrap("PARKING_FORBIDDEN" if bad else "NONE", "检测到违规停车" if bad else "未检测到违规停车")


@router.get("/api/geofences/{id:int}/statistics")
def geofence_stats(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    fence = get_row(db, Geofence, id, "围栏不存在")
    return wrap({"geofenceName": fence.name, "geofenceType": fence.type,
                 "totalViolations": sum(contains_point(fence, v.latitude, v.longitude) for v in db.query(Violation))})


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
