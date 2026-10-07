"""Reusable input types and schema construction, without business model imports."""
from datetime import date, datetime
from typing import Annotated, Literal
from pydantic import BeforeValidator, ConfigDict, Field, StringConstraints, create_model
from core.clock import parse_datetime, parse_date, date_at_midnight
from core.errors import fail

Name = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=255)]

Code = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64, pattern=r"^[A-Za-z0-9\u4e00-\u9fff_.-]+$")]

Short = Annotated[str, StringConstraints(strip_whitespace=True, max_length=255)]

Text = Annotated[str, StringConstraints(strip_whitespace=True, max_length=10000)]

Id = Annotated[int, Field(strict=True, gt=0)]

Count = Annotated[int, Field(strict=True, ge=0, le=1000000)]

PositiveCount = Annotated[int, Field(strict=True, gt=0, le=1000000)]

Percent = Annotated[int, Field(strict=True, ge=0, le=100)]

Coordinate = Annotated[float, Field(strict=True, allow_inf_nan=False)]

Latitude = Annotated[float, Field(strict=True, ge=-90, le=90, allow_inf_nan=False)]

Longitude = Annotated[float, Field(strict=True, ge=-180, le=180, allow_inf_nan=False)]

Money = Annotated[float, Field(strict=True, ge=0, le=100000000, allow_inf_nan=False)]

LocalTime = Annotated[datetime, BeforeValidator(parse_datetime)]

CalendarDate = Annotated[date, BeforeValidator(parse_date)]

MaintenanceDate = Annotated[datetime, BeforeValidator(date_at_midnight)]

def enum(values):
    return Literal[tuple(sorted(values))]

def build_schema(model, fields, update=False):
    definitions = {key: (typ, None if update else default) for key, (typ, default) in fields.items()}
    return create_model(model.__name__ + ("Update" if update else "Create"),
                        __config__=ConfigDict(extra="forbid", allow_inf_nan=False), **definitions)

VEHICLE_REF = {"vehicleId": (Id | None, None), "vehicleNumber": (Code | None, None)}

LOCATION = {"latitude": (Latitude | None, None), "longitude": (Longitude | None, None)}

EVENT_FIELDS = {**VEHICLE_REF, **LOCATION, "location": (Short | None, None), "description": (Text | None, None)}

def validate_coordinates(values):
    lat, lon = values.get("latitude"), values.get("longitude")
    if (lat is None) != (lon is None):
        fail(400, "经纬度必须同时填写或同时留空")
