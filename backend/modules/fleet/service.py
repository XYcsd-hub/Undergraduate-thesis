from core.errors import fail
from core.transactions import get_row
from modules.fleet.models import Vehicle, ParkingLot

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

def check_lot(db, id, vehicle_id=None):
    lot = get_row(db, ParkingLot, id, "停车点不存在")
    query = db.query(Vehicle).filter_by(parkingLotId=id)
    if vehicle_id:
        query = query.filter(Vehicle.id != vehicle_id)
    if query.count() >= (lot.totalSpaces or 0):
        fail(409, "停车点已满")
    return lot
