from typing import Annotated
from pydantic import Field
from core.validation import Name, Short, Text, Coordinate, Latitude, Longitude, enum, build_schema
from modules.geofences.models import Geofence

ENUMS = {(Geofence, 'type'): {'PARKING_ALLOWED', 'PARKING_FORBIDDEN', 'RECOMMENDED_RETURN', 'SLOW_ZONE', 'EXCLUSIVE_AREA'}}

CREATE_FIELDS = {Geofence: {'name': (Name, ...), 'type': (enum(ENUMS[Geofence, 'type']), ...), 'coordinates': (list[list[Coordinate]] | str | None, None), 'centerLatitude': (Latitude | None, None), 'centerLongitude': (Longitude | None, None), 'radius': (Annotated[float, Field(strict=True, gt=0, le=100000, allow_inf_nan=False)] | None, None), 'color': (Short | None, None), 'description': (Text | None, None)}}
UPDATE_FIELDS = {model: dict(fields) for model, fields in CREATE_FIELDS.items() if model not in {}}

CREATE_SCHEMAS = {model: build_schema(model, fields) for model, fields in CREATE_FIELDS.items()}
UPDATE_SCHEMAS = {model: build_schema(model, fields, True) for model, fields in UPDATE_FIELDS.items()}
