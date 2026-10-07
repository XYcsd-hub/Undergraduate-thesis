"""Coordinates generic record commands; business rules belong to module policies."""
from core.clock import now
from core.serialization import serialize
from core.transactions import get_row, lock_business
from core.validation import validate_coordinates
from application.catalog import BY_MODEL
from application.contracts import payload
from application.relations import guard_delete, synchronize_references
from modules.fleet.service import vehicle_reference
from modules.fleet.models import Vehicle

def scoped_query(db, model, user):
    policy = BY_MODEL[model]
    return policy.scope(db, model, user) if policy.scope else db.query(model)

def prepare_values(db, model, values, previous=None):
    combined = {column.name: getattr(previous, column.name) for column in model.__table__.columns} if previous else {}
    combined.update(values)
    if hasattr(model, "latitude"):
        validate_coordinates(combined)
    policy = BY_MODEL[model]
    if policy.vehicle_link and (not previous or "vehicleId" in values or "vehicleNumber" in values):
        vehicle_reference(db, values)
        combined.update(values)
    return policy.prepare(db, model, values, combined, previous) if policy.prepare else values

def create_record(db, model, data, user):
    policy = BY_MODEL[model]
    lock_business(db, user, require_admin=not policy.reportable)
    values = prepare_values(db, model, payload(model, data))
    timestamp = now()
    values.update(createTime=timestamp, updateTime=timestamp)
    if policy.initialize:
        policy.initialize(db, model, values, user, timestamp)
    row = model(**values)
    db.add(row)
    db.flush()
    return row

def update_record(db, model, id, data, user):
    lock_business(db, user)
    row = get_row(db, model, id)
    values = prepare_values(db, model, payload(model, data, update=True), row)
    old_number = row.vehicleNumber if model is Vehicle else None
    for key, value in values.items():
        setattr(row, key, value)
    row.updateTime = now()
    policy = BY_MODEL[model]
    if policy.after_update:
        policy.after_update(db, row, values)
    synchronize_references(db, row, old_number)
    return row

def delete_record(db, model, id, user):
    lock_business(db, user)
    row = get_row(db, model, id)
    guard_delete(db, model, row)
    db.delete(row)

def render_row(db, row):
    result = serialize(row)
    policy = BY_MODEL.get(type(row))
    return policy.present(db, row, result) if policy and policy.present else result
