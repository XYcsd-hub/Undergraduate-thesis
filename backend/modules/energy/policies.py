from core.resources import ResourcePolicy
from core.errors import fail
from core.clock import number
from modules.energy.models import Battery, BatteryStation
from modules.energy.service import refresh_inventory, update_health, station_inventory

def prepare(db, model, values, combined, previous):
    if model is BatteryStation and previous and ('totalSlots' in values):
        if values['totalSlots'] < db.query(Battery).filter_by(stationId=previous.id).count():
            fail(409, '总槽位不能少于现有电池数量')
    return values

def initialize(db, model, values, user, timestamp):
    if model is Battery:
        values.update(usedChargeCycles=0, healthStatus='GOOD', healthPercentage=100)
    if model is BatteryStation:
        values.update(stationCode=number('ST'), status='NORMAL', availableSlots=values['totalSlots'], totalBatteries=0, availableBatteries=0, chargingSlots=0)

def after_update(db, row, values):
    model = type(row)
    if model is BatteryStation:
        refresh_inventory(db, [row.id])
        db.query(Battery).filter_by(stationId=row.id).update({'stationName': row.stationName})
    if model is Battery and 'totalChargeCycles' in values:
        update_health(row)

def present(db, row, result):
    if isinstance(row, BatteryStation):
        result.update(station_inventory(db, row))
    return result

RESOURCE_POLICIES = {
    'batteries': ResourcePolicy(model=Battery, readable=False, reportable=False, vehicle_link=False, prepare=prepare, initialize=initialize, after_update=after_update, present=present),
    'stations': ResourcePolicy(model=BatteryStation, readable=True, reportable=False, vehicle_link=False, prepare=prepare, initialize=initialize, after_update=after_update, present=present),
}
