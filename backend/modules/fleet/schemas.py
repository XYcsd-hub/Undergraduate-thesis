from core.validation import Name, Code, Short, Text, Id, Count, PositiveCount, Percent, LocalTime, LOCATION, build_schema
from modules.fleet.models import Vehicle, ParkingLot

ENUMS = {(Vehicle, 'status'): {'IN_USE', 'MAINTENANCE', 'FAULT', 'SCRAPPED'}}

CREATE_FIELDS = {Vehicle: {'vehicleNumber': (Code, ...), 'parkingLotId': (Id | None, None), 'deploymentTime': (LocalTime | None, None), 'batteryLevel': (Percent, 100), 'totalMileage': (Count, 0), **LOCATION}, ParkingLot: {'name': (Name, ...), 'location': (Short | None, None), 'totalSpaces': (PositiveCount, 20), 'description': (Text | None, None), **LOCATION}}
UPDATE_FIELDS = {model: dict(fields) for model, fields in CREATE_FIELDS.items() if model not in {}}

CREATE_SCHEMAS = {model: build_schema(model, fields) for model, fields in CREATE_FIELDS.items()}
UPDATE_SCHEMAS = {model: build_schema(model, fields, True) for model, fields in UPDATE_FIELDS.items()}
