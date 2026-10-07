from core.validation import Name, Code, Short, PositiveCount, LOCATION, build_schema
from modules.energy.models import Battery, BatteryStation

ENUMS = {(Battery, 'healthStatus'): {'GOOD', 'FAIR', 'POOR', 'CRITICAL'}, (BatteryStation, 'status'): {'NORMAL', 'MAINTENANCE', 'FULL', 'CLOSED'}}

CREATE_FIELDS = {Battery: {'batteryNumber': (Code, ...), 'batteryModel': (Short | None, None), 'totalChargeCycles': (PositiveCount, 200)}, BatteryStation: {'stationName': (Name, ...), 'address': (Short | None, None), 'totalSlots': (PositiveCount, 10), **LOCATION}}
UPDATE_FIELDS = {model: dict(fields) for model, fields in CREATE_FIELDS.items() if model not in {}}
UPDATE_FIELDS[Battery] = {'batteryModel': (Short | None, None), 'totalChargeCycles': (PositiveCount, 200)}

CREATE_SCHEMAS = {model: build_schema(model, fields) for model, fields in CREATE_FIELDS.items()}
UPDATE_SCHEMAS = {model: build_schema(model, fields, True) for model, fields in UPDATE_FIELDS.items()}
