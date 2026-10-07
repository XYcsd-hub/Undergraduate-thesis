from modules.incidents.models import Accident, Violation

def scoped_query(db, model, user):
    query = db.query(model)
    if model in (Accident, Violation) and user.role != "admin":
        query = query.filter(model.reporterAccountId == user.id)
    return query
