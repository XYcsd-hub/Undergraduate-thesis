from core.resources import ResourcePolicy
from core.errors import fail
from core.clock import number
from core.transactions import get_row
from modules.operations.models import WorkOrder, Personnel
from modules.fleet.models import Vehicle, ParkingLot

def prepare(db, model, values, combined, previous):
    if model is WorkOrder:
        vehicle = get_row(db, Vehicle, values['vehicleId'], '车辆不存在')
        if values.get('sourceParkingLotId') is None:
            values['sourceParkingLotId'] = vehicle.parkingLotId
        if values.get('sourceParkingLotId'):
            source = get_row(db, ParkingLot, values['sourceParkingLotId'], '原停车点不存在')
            if vehicle.parkingLotId != source.id:
                fail(409, '原停车点与车辆当前归属不一致')
            values['sourceArea'] = source.name
        if values['type'] == 'DISPATCH':
            if not values.get('sourceParkingLotId'):
                fail(400, '车辆尚未归属停车点，请先确认原停车点后再调度')
            if not values.get('targetParkingLotId'):
                fail(400, '调度工单必须选择目标停车点')
            target = get_row(db, ParkingLot, values['targetParkingLotId'], '目标停车点不存在')
            if target.id == values.get('sourceParkingLotId'):
                fail(400, '目标停车点应与原停车点不同')
            values['targetArea'] = target.name
        elif values.get('targetParkingLotId'):
            values['targetArea'] = get_row(db, ParkingLot, values['targetParkingLotId'], '目标停车点不存在').name
    return values

def initialize(db, model, values, user, timestamp):
    if model is WorkOrder:
        values.update(orderNumber=number('WO'), status='PENDING')
    if model is Personnel:
        values.update(status='AVAILABLE', employeeNumber=values.get('employeeNumber') or number('EP'))
        if db.query(Personnel).filter_by(employeeNumber=values['employeeNumber']).first():
            fail(409, '员工编号已存在')

def after_update(db, row, values):
    model = type(row)
    if model is Personnel:
        db.query(WorkOrder).filter_by(personnelId=row.id).update({'personnelName': row.name})

RESOURCE_POLICIES = {
    'work-orders': ResourcePolicy(model=WorkOrder, readable=False, reportable=False, vehicle_link=True, prepare=prepare, initialize=initialize, after_update=after_update),
    'personnel': ResourcePolicy(model=Personnel, readable=False, reportable=False, vehicle_link=False, prepare=prepare, initialize=initialize, after_update=after_update),
}
