from core.validation import Short, Text, Money, MaintenanceDate, VEHICLE_REF, enum, build_schema
from modules.maintenance.models import Maintenance

ENUMS = {(Maintenance, 'type'): {'REGULAR', 'REPAIR', 'INSPECTION', 'BATTERY_REPLACEMENT', 'TIRE_REPLACEMENT', 'BRAKE_SERVICE', 'OTHER'}}

CREATE_FIELDS = {Maintenance: {**VEHICLE_REF, 'type': (enum(ENUMS[Maintenance, 'type']), ...), 'description': (Text | None, None), 'cost': (Money | None, None), 'operator': (Short | None, None), 'workshop': (Short | None, None), 'maintenanceDate': (MaintenanceDate, ...), 'nextMaintenanceDate': (MaintenanceDate | None, None)}}
UPDATE_FIELDS = {model: dict(fields) for model, fields in CREATE_FIELDS.items() if model not in {}}

CREATE_SCHEMAS = {model: build_schema(model, fields) for model, fields in CREATE_FIELDS.items()}
UPDATE_SCHEMAS = {model: build_schema(model, fields, True) for model, fields in UPDATE_FIELDS.items()}
