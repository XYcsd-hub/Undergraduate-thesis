"""Validated business input, local time and spatial rules shared by API routes."""
import json
import math
import re
import secrets
from datetime import date, datetime, timedelta, timezone
from typing import Annotated, Literal

from fastapi import HTTPException
from pydantic import BeforeValidator, ConfigDict, Field, StringConstraints, ValidationError, create_model

from models import (
    Accident, Battery, BatteryStation, Geofence, Maintenance, ParkingLot,
    Personnel, Vehicle, Violation, WorkOrder,
)

LOCAL_ZONE = timezone(timedelta(hours=8))


def now():
    return datetime.now(LOCAL_ZONE).replace(tzinfo=None)


def fail(status, message):
    raise HTTPException(status_code=status, detail=message)


def parse_datetime(value):
    if isinstance(value, datetime):
        parsed = value
    elif isinstance(value, str):
        try:
            parsed = datetime.fromisoformat(value.replace("Z", "+00:00"))
        except ValueError:
            raise ValueError("日期时间格式无效") from None
    else:
        raise ValueError("日期时间格式无效")
    if parsed.tzinfo is not None:
        parsed = parsed.astimezone(LOCAL_ZONE).replace(tzinfo=None)
    return parsed


def parse_date(value):
    if isinstance(value, date) and not isinstance(value, datetime):
        return value
    if not isinstance(value, str) or not re.fullmatch(r"\d{4}-\d{2}-\d{2}", value):
        raise ValueError("日历日期必须使用 YYYY-MM-DD")
    return date.fromisoformat(value)


def date_at_midnight(value):
    if isinstance(value, datetime) and value.time() == datetime.min.time() and value.tzinfo is None:
        return value  # Already validated by the route's request model.
    return datetime.combine(parse_date(value), datetime.min.time())


def parse_range(start, end):
    try:
        a, b = parse_datetime(start), parse_datetime(end)
    except ValueError:
        fail(400, "日期时间格式无效")
    if a > b:
        fail(400, "开始时间不能晚于结束时间")
    return a, b


def serial_value(value, field=None):
    if isinstance(value, datetime):
        if field in {"maintenanceDate", "nextMaintenanceDate"}:
            return value.date().isoformat()
        return value.replace(tzinfo=LOCAL_ZONE).isoformat()
    if isinstance(value, date):
        return value.isoformat()
    return value


def serialize(row):
    if row is None:
        return None
    return {c.name: serial_value(getattr(row, c.name), c.name)
            for c in row.__table__.columns if c.name not in {"passwordHash", "tokenHash"}}


def number(prefix):
    return prefix + now().strftime("%Y%m%d%H%M%S") + secrets.token_hex(6).upper()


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

ENUMS = {
    (Vehicle, "status"): {"IN_USE", "MAINTENANCE", "FAULT", "SCRAPPED"},
    (WorkOrder, "type"): {"DISPATCH", "BATTERY_SWAP", "MAINTENANCE", "VIOLATION", "REPAIR", "INSPECTION"},
    (WorkOrder, "status"): {"PENDING", "ASSIGNED", "ACCEPTED", "EXECUTING", "COMPLETED", "EXCEPTION", "CANCELLED"},
    (Battery, "healthStatus"): {"GOOD", "FAIR", "POOR", "CRITICAL"},
    (BatteryStation, "status"): {"NORMAL", "MAINTENANCE", "FULL", "CLOSED"},
    (Personnel, "status"): {"AVAILABLE", "BUSY", "OFF_DUTY", "ON_LEAVE"},
    (Geofence, "type"): {"PARKING_ALLOWED", "PARKING_FORBIDDEN", "RECOMMENDED_RETURN", "SLOW_ZONE", "EXCLUSIVE_AREA"},
    (Violation, "type"): {"ILLEGAL_PARKING", "SPEEDING", "WRONG_AREA", "RUSHING_RED_LIGHT", "TRESPASSING"},
    (Violation, "status"): {"DETECTED", "PENDING", "PROCESSING", "RESOLVED", "EXPIRED"},
    (Accident, "type"): {"COLLISION", "TURN_OVER", "FIRE", "BATTERY_EXPLOSION", "OTHER"},
    (Accident, "status"): {"REPORTED", "INVESTIGATING", "RESPONSIBILITY_DETERMINED", "NEGOTIATING", "RESOLVED", "CLOSED"},
    (Maintenance, "type"): {"REGULAR", "REPAIR", "INSPECTION", "BATTERY_REPLACEMENT", "TIRE_REPLACEMENT", "BRAKE_SERVICE", "OTHER"},
}


def validate_enum(model, field, value):
    if value is not None and (model, field) in ENUMS and value not in ENUMS[model, field]:
        fail(400, "请求参数错误")


def enum(model, field):
    return Literal[tuple(sorted(ENUMS[model, field]))]


VEHICLE_REF = {"vehicleId": (Id | None, None), "vehicleNumber": (Code | None, None)}
LOCATION = {"latitude": (Latitude | None, None), "longitude": (Longitude | None, None)}
EVENT_FIELDS = {**VEHICLE_REF, **LOCATION, "location": (Short | None, None), "description": (Text | None, None)}

CREATE_FIELDS = {
    Vehicle: {"vehicleNumber": (Code, ...), "parkingLotId": (Id | None, None),
              "deploymentTime": (LocalTime | None, None), "batteryLevel": (Percent, 100),
              "totalMileage": (Count, 0), **LOCATION},
    WorkOrder: {**VEHICLE_REF, "type": (enum(WorkOrder, "type"), ...),
                "sourceParkingLotId": (Id | None, None), "targetParkingLotId": (Id | None, None),
                "priority": (Literal["NORMAL", "HIGH"], "NORMAL"), "description": (Text | None, None)},
    Battery: {"batteryNumber": (Code, ...), "batteryModel": (Short | None, None),
              "totalChargeCycles": (PositiveCount, 200)},
    BatteryStation: {"stationName": (Name, ...), "address": (Short | None, None),
                     "totalSlots": (PositiveCount, 10), **LOCATION},
    Personnel: {"name": (Name, ...), "phone": (Short | None, None), "employeeNumber": (Code | None, None),
                "operationArea": (Short | None, None), "shiftSchedule": (Short | None, None),
                "joinDate": (CalendarDate | None, None)},
    Geofence: {"name": (Name, ...), "type": (enum(Geofence, "type"), ...),
               "coordinates": (list[list[Coordinate]] | str | None, None),
               "centerLatitude": (Latitude | None, None), "centerLongitude": (Longitude | None, None),
               "radius": (Annotated[float, Field(strict=True, gt=0, le=100000, allow_inf_nan=False)] | None, None),
               "color": (Short | None, None), "description": (Text | None, None)},
    Violation: {**EVENT_FIELDS, "type": (enum(Violation, "type"), ...),
                "violationTime": (LocalTime | None, None), "evidence": (Text | None, None)},
    Accident: {**EVENT_FIELDS, "type": (enum(Accident, "type"), ...), "accidentTime": (LocalTime | None, None)},
    Maintenance: {**VEHICLE_REF, "type": (enum(Maintenance, "type"), ...),
                  "description": (Text | None, None), "cost": (Money | None, None),
                  "operator": (Short | None, None), "workshop": (Short | None, None),
                  "maintenanceDate": (MaintenanceDate, ...), "nextMaintenanceDate": (MaintenanceDate | None, None)},
    ParkingLot: {"name": (Name, ...), "location": (Short | None, None), "totalSpaces": (PositiveCount, 20),
                 "description": (Text | None, None), **LOCATION},
}

UPDATE_FIELDS = {model: dict(fields) for model, fields in CREATE_FIELDS.items() if model not in {WorkOrder, Violation}}
UPDATE_FIELDS[Battery] = {"batteryModel": (Short | None, None), "totalChargeCycles": (PositiveCount, 200)}
UPDATE_FIELDS[Personnel].pop("employeeNumber")
UPDATE_FIELDS[Accident].update({
    "status": (enum(Accident, "status"), ...), "causeAnalysis": (Text | None, None),
    "responsibility": (Short | None, None), "liabilityPercentage": (Short | None, None),
    "damageAssessment": (Text | None, None), "estimatedCost": (Money | None, None), "actualCost": (Money | None, None),
    "insuranceClaimNumber": (Short | None, None), "insuranceProcessed": (Annotated[bool, Field(strict=True)], False),
    "handlingResult": (Text | None, None),
})


def build_schema(model, fields, update=False):
    definitions = {key: (typ, None if update else default) for key, (typ, default) in fields.items()}
    return create_model(model.__name__ + ("Update" if update else "Create"),
                        __config__=ConfigDict(extra="forbid", allow_inf_nan=False), **definitions)


CREATE_SCHEMAS = {m: build_schema(m, f) for m, f in CREATE_FIELDS.items()}
UPDATE_SCHEMAS = {m: build_schema(m, f, True) for m, f in UPDATE_FIELDS.items()}


def payload(model, data, update=False):
    try:
        schema = (UPDATE_SCHEMAS if update else CREATE_SCHEMAS)[model]
        return schema.model_validate(data).model_dump(exclude_unset=update)
    except ValidationError:
        fail(400, "请求参数错误，请检查必填项、字段类型和取值范围")


def validate_coordinates(values):
    lat, lon = values.get("latitude"), values.get("longitude")
    if (lat is None) != (lon is None):
        fail(400, "经纬度必须同时填写或同时留空")


def polygon_points(value):
    try:
        points = json.loads(value) if isinstance(value, str) else value
        if not isinstance(points, list) or not 3 <= len(points) <= 501:
            raise ValueError()
        points = [tuple(p) for p in points]
        if points[0] == points[-1]:
            points.pop()
        if len(set(points)) != len(points) or not 3 <= len(points) <= 500:
            raise ValueError()
        for p in points:
            if len(p) != 2 or any(isinstance(x, bool) or not isinstance(x, (float, int)) or not math.isfinite(x) for x in p):
                raise ValueError()
            if not -180 <= p[0] <= 180 or not -90 <= p[1] <= 90:
                raise ValueError()
        if abs(sum(a[0]*b[1]-b[0]*a[1] for a,b in zip(points, points[1:]+points[:1]))) < 1e-12:
            raise ValueError()
        segments = list(zip(points, points[1:] + points[:1]))
        for i, (a,b) in enumerate(segments):
            for j, (c,d) in enumerate(segments):
                if j <= i+1 or (i == 0 and j == len(segments)-1):
                    continue
                if segments_intersect(a,b,c,d):
                    raise ValueError()
        return points
    except (ValueError, TypeError, IndexError):
        fail(400, "多边形必须为有效、无自交的经纬度单环（3至500个顶点）")


def cross(a,b,c):
    return (b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0])


def on_segment(a,b,p):
    return abs(cross(a,b,p)) <= 1e-10 and min(a[0],b[0])-1e-10 <= p[0] <= max(a[0],b[0])+1e-10 and min(a[1],b[1])-1e-10 <= p[1] <= max(a[1],b[1])+1e-10


def segments_intersect(a,b,c,d):
    return (cross(a,b,c)*cross(a,b,d) < 0 and cross(c,d,a)*cross(c,d,b) < 0) or any((on_segment(a,b,c),on_segment(a,b,d),on_segment(c,d,a),on_segment(c,d,b)))


def validate_geofence(values):
    coordinates = values.get("coordinates")
    circle = [values.get(k) for k in ("centerLatitude", "centerLongitude", "radius")]
    if coordinates not in (None, "", []):
        if any(v is not None for v in circle):
            fail(400, "请选择圆形或多边形其中一种围栏")
        values["coordinates"] = json.dumps(polygon_points(coordinates), separators=(",", ":"))
    elif not all(v is not None for v in circle):
        fail(400, "圆形围栏需要圆心和半径")
    else:
        values["coordinates"] = None


def contains_point(fence, lat, lon):
    if lat is None or lon is None:
        return False
    if fence.coordinates:
        try:
            points = polygon_points(fence.coordinates)
        except HTTPException:
            return False  # Historical malformed shapes remain available for administrator review.
        p = (lon, lat)
        inside = False
        for a,b in zip(points, points[1:]+points[:1]):
            if on_segment(a,b,p):
                return True
            if (a[1] > lat) != (b[1] > lat) and lon < (b[0]-a[0])*(lat-a[1])/(b[1]-a[1])+a[0]:
                inside = not inside
        return inside
    if any(v is None for v in (fence.centerLatitude, fence.centerLongitude, fence.radius)):
        return False
    a = math.sin(math.radians(lat-fence.centerLatitude)/2)**2 + math.cos(math.radians(lat))*math.cos(math.radians(fence.centerLatitude))*math.sin(math.radians(lon-fence.centerLongitude)/2)**2
    return 6371000*2*math.asin(math.sqrt(min(1,max(0,a)))) <= fence.radius + 1e-7
