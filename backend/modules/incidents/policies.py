from core.resources import ResourcePolicy
from core.clock import number
from modules.incidents.models import Violation, Accident
from modules.incidents.service import scoped_query

def prepare(db, model, values, combined, previous):

    return values

def initialize(db, model, values, user, timestamp):
    if model is Violation:
        values.update(violationNumber=number('VIO'), status='DETECTED', reporterAccountId=user.id, violationTime=values.get('violationTime') or timestamp)
    if model is Accident:
        values.update(accidentNumber=number('ACC'), status='REPORTED', reporterAccountId=user.id, insuranceProcessed=False, accidentTime=values.get('accidentTime') or timestamp)

def after_update(db, row, values):
    model = type(row)
    return None

RESOURCE_POLICIES = {
    'violations': ResourcePolicy(model=Violation, readable=True, reportable=True, vehicle_link=True, prepare=prepare, initialize=initialize, after_update=after_update, scope=scoped_query),
    'accidents': ResourcePolicy(model=Accident, readable=True, reportable=True, vehicle_link=True, prepare=prepare, initialize=initialize, after_update=after_update, scope=scoped_query),
}
