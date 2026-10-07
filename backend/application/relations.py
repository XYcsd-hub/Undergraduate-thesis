from sqlalchemy import or_
from core.errors import fail
from modules.fleet.models import Vehicle, ParkingLot
from modules.operations.models import WorkOrder, Personnel
from modules.operations.service import TERMINAL
from modules.energy.models import Battery, BatteryStation
from modules.incidents.models import Accident, Violation
from modules.maintenance.models import Maintenance

def synchronize_references(db, row, old_number):
    model = type(row)
    if model is Vehicle and row.vehicleNumber != old_number:
        for related in (WorkOrder, Violation, Accident, Maintenance):
            db.query(related).filter_by(vehicleId=row.id).update({'vehicleNumber': row.vehicleNumber})
        db.query(Battery).filter_by(currentVehicleId=row.id).update({'currentVehicleNumber': row.vehicleNumber})
    if model is ParkingLot:
        db.query(WorkOrder).filter_by(sourceParkingLotId=row.id).update({'sourceArea': row.name})
        db.query(WorkOrder).filter_by(targetParkingLotId=row.id).update({'targetArea': row.name})

def guard_delete(db, model, row):
    id = row.id
    if model is WorkOrder and row.status not in TERMINAL:
        fail(409, '活动工单不能删除，请先取消或结束')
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
        fail(409, '已分配位置的电池不能删除')
    if any((db.query(m).filter(condition).first() for m, condition in references)):
        fail(409, '记录仍被业务数据引用，不能删除')

def detach_reporter(db, account_id):
    for model in (Accident, Violation):
        db.query(model).filter_by(reporterAccountId=account_id).update({"reporterAccountId": None})
