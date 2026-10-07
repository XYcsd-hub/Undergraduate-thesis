"""Transactional business operations. Callers commit once after a successful operation."""
from sqlalchemy import or_

from domain import fail, now, number, payload, validate_coordinates, validate_geofence
from models import (
    Account, Accident, Battery, BatteryStation, Geofence, Maintenance, ParkingLot,
    Personnel, StatusLog, SystemSetting, Vehicle, Violation, WorkOrder,
)

ACTIVE = ("ASSIGNED", "ACCEPTED", "EXECUTING")
TERMINAL = ("COMPLETED", "EXCEPTION", "CANCELLED")


def lock_business(db, user=None, require_admin=True):
    # A single DB-backed write lock is intentional for this small local demo.
    # Unlike a Python lock, it also protects two server processes and transactions.
    lock = db.query(SystemSetting).filter_by(settingKey="business_write_lock").with_for_update().first()
    if lock is None:
        fail(503, "数据库尚未初始化，请先运行数据库迁移")
    if user is not None:
        db.refresh(user)
        if require_admin and user.role != "admin":
            fail(403, "无权执行此操作")


def get_row(db, model, id, message="记录不存在"):
    row = db.get(model, id)
    if row is None:
        fail(404, message)
    return row


def scoped_query(db, model, user):
    query = db.query(model)
    if model in (Accident, Violation) and user.role != "admin":
        query = query.filter(model.reporterAccountId == user.id)
    return query


def vehicle_reference(db, values, required=True):
    identifier, code = values.get("vehicleId"), values.get("vehicleNumber")
    if not identifier and not code:
        if required:
            fail(400, "请选择有效车辆")
        return None
    vehicle = db.get(Vehicle, identifier) if identifier else db.query(Vehicle).filter_by(vehicleNumber=code).first()
    if vehicle is None:
        fail(400, "车辆不存在")
    if code and code != vehicle.vehicleNumber:
        fail(400, "车辆编号与车辆ID不一致")
    values["vehicleId"] = vehicle.id
    values["vehicleNumber"] = vehicle.vehicleNumber
    return vehicle


def station_inventory(db, station):
    count = db.query(Battery).filter_by(stationId=station.id).count()
    return {"totalBatteries": count, "availableBatteries": count,
            "availableSlots": max(0, (station.totalSlots or 0) - count), "chargingSlots": 0}


def refresh_inventory(db, ids):
    db.flush()
    for id in sorted(set(x for x in ids if x)):
        station = db.get(BatteryStation, id)
        if station:
            for key, value in station_inventory(db, station).items():
                setattr(station, key, value)
            station.updateTime = now()


def check_lot(db, id, vehicle_id=None):
    lot = get_row(db, ParkingLot, id, "停车点不存在")
    query = db.query(Vehicle).filter_by(parkingLotId=id)
    if vehicle_id:
        query = query.filter(Vehicle.id != vehicle_id)
    if query.count() >= (lot.totalSpaces or 0):
        fail(409, "停车点已满")
    return lot


def prepare_values(db, model, values, previous=None):
    combined = {c.name: getattr(previous, c.name) for c in model.__table__.columns} if previous else {}
    combined.update(values)
    if hasattr(model, "latitude"):
        validate_coordinates(combined)
    if model is Vehicle:
        if combined.get("parkingLotId"):
            check_lot(db, combined["parkingLotId"], previous.id if previous else None)
        if "vehicleNumber" in values:
            other = db.query(Vehicle).filter_by(vehicleNumber=values["vehicleNumber"]).first()
            if other is not None and (previous is None or other.id != previous.id):
                fail(409, "车辆编号已存在")
    if model in (WorkOrder, Accident, Violation, Maintenance):
        if not previous or "vehicleId" in values or "vehicleNumber" in values:
            vehicle_reference(db, values)
            combined.update(values)
    if model is WorkOrder:
        vehicle = get_row(db, Vehicle, values["vehicleId"], "车辆不存在")
        if values.get("sourceParkingLotId") is None:
            values["sourceParkingLotId"] = vehicle.parkingLotId
        if values.get("sourceParkingLotId"):
            source = get_row(db, ParkingLot, values["sourceParkingLotId"], "原停车点不存在")
            if vehicle.parkingLotId != source.id:
                fail(409, "原停车点与车辆当前归属不一致")
            values["sourceArea"] = source.name
        if values["type"] == "DISPATCH":
            if not values.get("sourceParkingLotId"):
                fail(400, "车辆尚未归属停车点，请先确认原停车点后再调度")
            if not values.get("targetParkingLotId"):
                fail(400, "调度工单必须选择目标停车点")
            target = get_row(db, ParkingLot, values["targetParkingLotId"], "目标停车点不存在")
            if target.id == values.get("sourceParkingLotId"):
                fail(400, "目标停车点应与原停车点不同")
            values["targetArea"] = target.name
        elif values.get("targetParkingLotId"):
            values["targetArea"] = get_row(db, ParkingLot, values["targetParkingLotId"], "目标停车点不存在").name
    if model is Maintenance and combined.get("nextMaintenanceDate") and combined.get("maintenanceDate") and combined["nextMaintenanceDate"] < combined["maintenanceDate"]:
        fail(400, "下次维保日期不能早于本次维保日期")
    if model is Geofence:
        validate_geofence(combined)
        values["coordinates"] = combined.get("coordinates")
    if model is BatteryStation and previous and "totalSlots" in values:
        if values["totalSlots"] < db.query(Battery).filter_by(stationId=previous.id).count():
            fail(409, "总槽位不能少于现有电池数量")
    if model is ParkingLot and previous and "totalSpaces" in values:
        if values["totalSpaces"] < db.query(Vehicle).filter_by(parkingLotId=previous.id).count():
            fail(409, "停车容量不能少于当前车辆数")
    return values


def create_record(db, model, data, user):
    lock_business(db, user, require_admin=model not in (Accident, Violation))
    values = prepare_values(db, model, payload(model, data))
    timestamp = now()
    values.update(createTime=timestamp, updateTime=timestamp)
    if model is Vehicle:
        values.update(status="IN_USE", deploymentTime=values.get("deploymentTime") or timestamp)
    elif model is WorkOrder:
        values.update(orderNumber=number("WO"), status="PENDING")
    elif model is Battery:
        values.update(usedChargeCycles=0, healthStatus="GOOD", healthPercentage=100)
    elif model is BatteryStation:
        values.update(stationCode=number("ST"), status="NORMAL", availableSlots=values["totalSlots"],
                      totalBatteries=0, availableBatteries=0, chargingSlots=0)
    elif model is Personnel:
        values.update(status="AVAILABLE", employeeNumber=values.get("employeeNumber") or number("EP"))
        if db.query(Personnel).filter_by(employeeNumber=values["employeeNumber"]).first():
            fail(409, "员工编号已存在")
    elif model is Geofence:
        values.update(vehicleCount=0, violationCount=0)
    elif model is Violation:
        values.update(violationNumber=number("VIO"), status="DETECTED", reporterAccountId=user.id,
                      violationTime=values.get("violationTime") or timestamp)
    elif model is Accident:
        values.update(accidentNumber=number("ACC"), status="REPORTED", reporterAccountId=user.id,
                      insuranceProcessed=False, accidentTime=values.get("accidentTime") or timestamp)
    elif model is ParkingLot:
        values["occupiedSpaces"] = 0
    row = model(**values)
    db.add(row)
    db.flush()
    return row


def update_record(db, model, id, data, user):
    lock_business(db, user)
    row = get_row(db, model, id)
    values = prepare_values(db, model, payload(model, data, update=True), row)
    old_number = row.vehicleNumber if model is Vehicle else None
    for key, value in values.items():
        setattr(row, key, value)
    row.updateTime = now()
    if model is Vehicle and row.vehicleNumber != old_number:
        for related in (WorkOrder, Violation, Accident, Maintenance):
            db.query(related).filter_by(vehicleId=row.id).update({"vehicleNumber": row.vehicleNumber})
        db.query(Battery).filter_by(currentVehicleId=row.id).update({"currentVehicleNumber": row.vehicleNumber})
    if model is BatteryStation:
        refresh_inventory(db, [row.id])
        db.query(Battery).filter_by(stationId=row.id).update({"stationName": row.stationName})
    if model is Battery and "totalChargeCycles" in values:
        update_health(row)
    if model is Personnel:
        db.query(WorkOrder).filter_by(personnelId=row.id).update({"personnelName": row.name})
    if model is ParkingLot:
        db.query(WorkOrder).filter_by(sourceParkingLotId=row.id).update({"sourceArea": row.name})
        db.query(WorkOrder).filter_by(targetParkingLotId=row.id).update({"targetArea": row.name})
    return row


def delete_record(db, model, id, user):
    lock_business(db, user)
    row = get_row(db, model, id)
    if model is WorkOrder and row.status not in TERMINAL:
        fail(409, "活动工单不能删除，请先取消或结束")
    references = []
    if model is Vehicle:
        references = [(m, m.vehicleId == id) for m in (WorkOrder, Violation, Accident, Maintenance)]
        references.append((Battery, Battery.currentVehicleId == id))
    elif model is ParkingLot:
        references = [(Vehicle, Vehicle.parkingLotId == id), (WorkOrder, or_(WorkOrder.sourceParkingLotId == id, WorkOrder.targetParkingLotId == id))]
    elif model is Personnel:
        references = [(WorkOrder, WorkOrder.personnelId == id)]
    elif model is BatteryStation:
        references = [(Battery, Battery.stationId == id)]
    elif model is WorkOrder:
        references = [(Violation, Violation.workOrderId == id), (Accident, Accident.workOrderId == id)]
    elif model is Battery and (row.currentVehicleId or row.stationId):
        fail(409, "已分配位置的电池不能删除")
    if any(db.query(m).filter(condition).first() for m, condition in references):
        fail(409, "记录仍被业务数据引用，不能删除")
    db.delete(row)


def require_state(order, allowed):
    if order.status not in allowed:
        fail(409, "当前工单状态不允许此操作")


def release_person(db, personnel_id, excluding_order):
    if not personnel_id:
        return
    person = get_row(db, Personnel, personnel_id, "关联人员不存在，请先核对历史数据")
    other = db.query(WorkOrder).filter(WorkOrder.personnelId == personnel_id, WorkOrder.id != excluding_order, WorkOrder.status.in_(ACTIVE)).first()
    person.status = "BUSY" if other else "AVAILABLE"
    person.updateTime = now()


def assign_order(db, id, personnel_id, user):
    lock_business(db, user)
    order = get_row(db, WorkOrder, id, "工单不存在")
    require_state(order, ("PENDING", "ASSIGNED", "ACCEPTED"))
    person = get_row(db, Personnel, personnel_id, "运维人员不存在")
    if order.personnelId == person.id and order.status in ("ASSIGNED", "ACCEPTED"):
        return order
    if person.status != "AVAILABLE" or db.query(WorkOrder).filter(WorkOrder.personnelId == person.id, WorkOrder.status.in_(ACTIVE)).first():
        fail(409, "运维人员已有活动工单或当前不可用")
    release_person(db, order.personnelId, order.id)
    order.personnelId, order.personnelName = person.id, person.name
    order.status, order.assignedTime, order.acceptedTime = "ASSIGNED", now(), None
    order.updateTime = now()
    person.status, person.updateTime = "BUSY", now()
    return order


def transition_order(db, id, action, user, **details):
    lock_business(db, user)
    order = get_row(db, WorkOrder, id, "工单不存在")
    rules = {"accept": (("ASSIGNED",), "ACCEPTED"), "start": (("ACCEPTED",), "EXECUTING"),
             "complete": (("EXECUTING",), "COMPLETED"), "exception": (ACTIVE, "EXCEPTION"),
             "cancel": (("PENDING", "ASSIGNED", "ACCEPTED"), "CANCELLED")}
    allowed, target = rules[action]
    require_state(order, allowed)
    timestamp = now()
    if action in ("accept", "start", "complete"):
        get_row(db, Personnel, order.personnelId, "工单尚未分配有效人员")
    if action == "complete":
        vehicle = get_row(db, Vehicle, order.vehicleId, "工单缺少有效车辆关联，请核对历史记录")
        if order.type == "DISPATCH":
            if vehicle.parkingLotId != order.sourceParkingLotId:
                fail(409, "车辆停车点已变化，请核对调度工单")
            if not order.targetParkingLotId:
                fail(409, "工单缺少目标停车点，请核对历史记录")
            check_lot(db, order.targetParkingLotId, vehicle.id)
            vehicle.parkingLotId = order.targetParkingLotId
            # A dispatch confirmation establishes parking ownership, not a GPS reading.
            vehicle.latitude = vehicle.longitude = None
        elif order.type == "BATTERY_SWAP":
            vehicle.batteryLevel = 100
        vehicle.updateTime = timestamp
        order.completedTime = order.executionEndTime = timestamp
        order.evaluation, order.rating = details.get("evaluation"), details.get("rating")
    elif action == "accept":
        order.acceptedTime = timestamp
    elif action == "start":
        order.executionStartTime = timestamp
    elif action == "exception":
        order.exceptionReason = details["reason"]
        if order.executionStartTime:
            order.executionEndTime = timestamp
    order.status, order.updateTime = target, timestamp
    if target in TERMINAL:
        release_person(db, order.personnelId, order.id)
    return order


def move_battery(db, id, target_kind, target_id, user):
    lock_business(db, user)
    battery = get_row(db, Battery, id, "电池不存在")
    if battery.currentVehicleId and battery.stationId:
        fail(409, "电池历史位置存在冲突，请先核对")
    old_station = battery.stationId
    old_vehicle = db.get(Vehicle, battery.currentVehicleId) if battery.currentVehicleId else None
    if battery.currentVehicleId and (old_vehicle is None or db.query(Battery).filter_by(currentVehicleId=battery.currentVehicleId).count() != 1):
        fail(409, "电池历史车辆关联存在冲突，请先核对")
    if old_station and db.get(BatteryStation, old_station) is None:
        fail(409, "电池历史换电站不存在，请先核对")
    if target_kind == "vehicle":
        target = get_row(db, Vehicle, target_id, "车辆不存在")
        occupants = db.query(Battery).filter_by(currentVehicleId=target.id).all()
        if any(b.id != battery.id for b in occupants):
            fail(409, "目标车辆已有电池，请先将原电池回库")
        if battery.currentVehicleId == target.id:
            return battery
        if target.status in ("FAULT", "SCRAPPED"):
            fail(409, "故障或报废车辆不能安装电池")
        if old_vehicle:
            old_vehicle.batteryLevel, old_vehicle.updateTime = 0, now()
        battery.currentVehicleId, battery.currentVehicleNumber = target.id, target.vehicleNumber
        battery.stationId = battery.stationName = None
        target.batteryLevel, target.updateTime = 100, now()
    else:
        target = get_row(db, BatteryStation, target_id, "换电站不存在")
        if battery.stationId == target.id:
            return battery
        if target.status != "NORMAL":
            fail(409, "目标换电站当前不可用")
        if db.query(Battery).filter_by(stationId=target.id).count() >= (target.totalSlots or 0):
            fail(409, "换电站槽位已满")
        if old_vehicle:
            old_vehicle.batteryLevel, old_vehicle.updateTime = 0, now()
        battery.currentVehicleId = battery.currentVehicleNumber = None
        battery.stationId, battery.stationName = target.id, target.stationName
    battery.lastSwapTime = battery.updateTime = now()
    refresh_inventory(db, [old_station, battery.stationId])
    return battery


def record_charge(db, id, user):
    lock_business(db, user)
    battery = get_row(db, Battery, id, "电池不存在")
    battery.usedChargeCycles = (battery.usedChargeCycles or 0) + 1
    update_health(battery)
    battery.updateTime = now()
    return battery


def update_health(battery):
    capacity = battery.totalChargeCycles or 200
    battery.healthPercentage = max(0, 100 - battery.usedChargeCycles / capacity * 100)
    health = battery.healthPercentage
    battery.healthStatus = "CRITICAL" if health < 30 else "POOR" if health < 50 else "FAIR" if health < 80 else "GOOD"
