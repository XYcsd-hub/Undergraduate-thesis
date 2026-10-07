from typing import Literal
from core.validation import Name, Code, Short, Text, Id, CalendarDate, VEHICLE_REF, enum, build_schema
from modules.operations.models import WorkOrder, Personnel

ENUMS = {(WorkOrder, 'type'): {'DISPATCH', 'BATTERY_SWAP', 'MAINTENANCE', 'VIOLATION', 'REPAIR', 'INSPECTION'}, (WorkOrder, 'status'): {'PENDING', 'ASSIGNED', 'ACCEPTED', 'EXECUTING', 'COMPLETED', 'EXCEPTION', 'CANCELLED'}, (Personnel, 'status'): {'AVAILABLE', 'BUSY', 'OFF_DUTY', 'ON_LEAVE'}}

CREATE_FIELDS = {WorkOrder: {**VEHICLE_REF, 'type': (enum(ENUMS[WorkOrder, 'type']), ...), 'sourceParkingLotId': (Id | None, None), 'targetParkingLotId': (Id | None, None), 'priority': (Literal['NORMAL', 'HIGH'], 'NORMAL'), 'description': (Text | None, None)}, Personnel: {'name': (Name, ...), 'phone': (Short | None, None), 'employeeNumber': (Code | None, None), 'operationArea': (Short | None, None), 'shiftSchedule': (Short | None, None), 'joinDate': (CalendarDate | None, None)}}
UPDATE_FIELDS = {model: dict(fields) for model, fields in CREATE_FIELDS.items() if model not in {WorkOrder}}
UPDATE_FIELDS[Personnel].pop('employeeNumber')

CREATE_SCHEMAS = {model: build_schema(model, fields) for model, fields in CREATE_FIELDS.items()}
UPDATE_SCHEMAS = {model: build_schema(model, fields, True) for model, fields in UPDATE_FIELDS.items()}
