from core.resources import ResourcePolicy
from core.errors import fail
from modules.maintenance.models import Maintenance

def prepare(db, model, values, combined, previous):
    if model is Maintenance and combined.get('nextMaintenanceDate') and combined.get('maintenanceDate') and (combined['nextMaintenanceDate'] < combined['maintenanceDate']):
        fail(400, '下次维保日期不能早于本次维保日期')
    return values

def initialize(db, model, values, user, timestamp):
    return None

def after_update(db, row, values):
    model = type(row)
    return None

RESOURCE_POLICIES = {
    'maintenance': ResourcePolicy(model=Maintenance, readable=False, reportable=False, vehicle_link=True, prepare=prepare, initialize=initialize, after_update=after_update),
}
