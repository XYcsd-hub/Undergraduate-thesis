from core.resources import ResourcePolicy
from core.errors import fail
from modules.fleet.models import Vehicle, ParkingLot
from modules.fleet.service import check_lot

def prepare(db, model, values, combined, previous):
    if model is Vehicle:
        if combined.get('parkingLotId'):
            check_lot(db, combined['parkingLotId'], previous.id if previous else None)
        if 'vehicleNumber' in values:
            other = db.query(Vehicle).filter_by(vehicleNumber=values['vehicleNumber']).first()
            if other is not None and (previous is None or other.id != previous.id):
                fail(409, '车辆编号已存在')
    if model is ParkingLot and previous and ('totalSpaces' in values):
        if values['totalSpaces'] < db.query(Vehicle).filter_by(parkingLotId=previous.id).count():
            fail(409, '停车容量不能少于当前车辆数')
    return values

def initialize(db, model, values, user, timestamp):
    if model is Vehicle:
        values.update(status='IN_USE', deploymentTime=values.get('deploymentTime') or timestamp)
    if model is ParkingLot:
        values['occupiedSpaces'] = 0

def after_update(db, row, values):
    model = type(row)
    return None

def present(db, row, result):
    if isinstance(row, ParkingLot):
        result["occupiedSpaces"] = db.query(Vehicle).filter_by(parkingLotId=row.id).count()
    return result

RESOURCE_POLICIES = {
    'vehicles': ResourcePolicy(model=Vehicle, readable=True, reportable=False, vehicle_link=False, prepare=prepare, initialize=initialize, after_update=after_update, present=present),
    'parking-lots': ResourcePolicy(model=ParkingLot, readable=True, reportable=False, vehicle_link=False, prepare=prepare, initialize=initialize, after_update=after_update, present=present),
}
