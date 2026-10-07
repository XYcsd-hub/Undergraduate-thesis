from typing import Annotated
from pydantic import Field
from core.validation import Short, Text, Money, LocalTime, EVENT_FIELDS, enum, build_schema
from modules.incidents.models import Violation, Accident

ENUMS = {(Violation, 'type'): {'ILLEGAL_PARKING', 'SPEEDING', 'WRONG_AREA', 'RUSHING_RED_LIGHT', 'TRESPASSING'}, (Violation, 'status'): {'DETECTED', 'PENDING', 'PROCESSING', 'RESOLVED', 'EXPIRED'}, (Accident, 'type'): {'COLLISION', 'TURN_OVER', 'FIRE', 'BATTERY_EXPLOSION', 'OTHER'}, (Accident, 'status'): {'REPORTED', 'INVESTIGATING', 'RESPONSIBILITY_DETERMINED', 'NEGOTIATING', 'RESOLVED', 'CLOSED'}}

CREATE_FIELDS = {Violation: {**EVENT_FIELDS, 'type': (enum(ENUMS[Violation, 'type']), ...), 'violationTime': (LocalTime | None, None), 'evidence': (Text | None, None)}, Accident: {**EVENT_FIELDS, 'type': (enum(ENUMS[Accident, 'type']), ...), 'accidentTime': (LocalTime | None, None)}}
UPDATE_FIELDS = {model: dict(fields) for model, fields in CREATE_FIELDS.items() if model not in {Violation}}
UPDATE_FIELDS[Accident].update({'status': (enum(ENUMS[Accident, 'status']), ...), 'causeAnalysis': (Text | None, None), 'responsibility': (Short | None, None), 'liabilityPercentage': (Short | None, None), 'damageAssessment': (Text | None, None), 'estimatedCost': (Money | None, None), 'actualCost': (Money | None, None), 'insuranceClaimNumber': (Short | None, None), 'insuranceProcessed': (Annotated[bool, Field(strict=True)], False), 'handlingResult': (Text | None, None)})

CREATE_SCHEMAS = {model: build_schema(model, fields) for model, fields in CREATE_FIELDS.items()}
UPDATE_SCHEMAS = {model: build_schema(model, fields, True) for model, fields in UPDATE_FIELDS.items()}
