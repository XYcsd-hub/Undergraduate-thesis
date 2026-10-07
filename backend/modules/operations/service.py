from core.errors import fail
from core.clock import now
from core.transactions import lock_business, get_row
from modules.operations.models import WorkOrder, Personnel
from modules.fleet.models import Vehicle
from modules.fleet.service import check_lot

ACTIVE = ("ASSIGNED", "ACCEPTED", "EXECUTING")

TERMINAL = ("COMPLETED", "EXCEPTION", "CANCELLED")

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
