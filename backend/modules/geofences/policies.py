from core.resources import ResourcePolicy
from modules.geofences.models import Geofence
from modules.geofences.geometry import validate_geofence

def prepare(db, model, values, combined, previous):
    if model is Geofence:
        validate_geofence(combined)
        values['coordinates'] = combined.get('coordinates')
    return values

def initialize(db, model, values, user, timestamp):
    if model is Geofence:
        values.update(vehicleCount=0, violationCount=0)

def after_update(db, row, values):
    model = type(row)
    return None

RESOURCE_POLICIES = {
    'geofences': ResourcePolicy(model=Geofence, readable=False, reportable=False, vehicle_link=False, prepare=prepare, initialize=initialize, after_update=after_update),
}
