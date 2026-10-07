"""Compatibility facade for existing scripts; no business implementations here."""
from core.errors import fail
from core.clock import LOCAL_ZONE, now, parse_datetime, parse_date, date_at_midnight, parse_range, serial_value, number
from core.serialization import serialize
from core.validation import Name, Code, Short, Text, Id, Count, PositiveCount, Percent, Coordinate, Latitude, Longitude, Money, LocalTime, CalendarDate, MaintenanceDate, VEHICLE_REF, LOCATION, EVENT_FIELDS, enum as enum_values, build_schema, validate_coordinates
from application.contracts import ENUMS, CREATE_FIELDS, UPDATE_FIELDS, CREATE_SCHEMAS, UPDATE_SCHEMAS, validate_enum, payload
from modules.geofences.geometry import polygon_points, cross, on_segment, segments_intersect, validate_geofence, contains_point

def enum(model, field):
    return enum_values(ENUMS[model, field])
