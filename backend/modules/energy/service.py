from core.errors import fail
from core.clock import now
from core.transactions import lock_business, get_row
from modules.energy.models import Battery, BatteryStation
from modules.fleet.models import Vehicle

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
