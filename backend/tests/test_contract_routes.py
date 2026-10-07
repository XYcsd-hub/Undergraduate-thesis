import re
import json
from pathlib import Path
from app import app

def normalize(path):
    path=path.replace(":int","")
    return re.sub(r"\{[^}]+\}","{}",path)

def legacy_contracts():
    manifest=json.loads((Path(__file__).parent/"legacy_routes.json").read_text(encoding="utf-8"))
    return {(route["method"],route["path"]) for route in manifest}

def test_python_routes_match_every_spring_route_before_removal():
    expected=legacy_contracts()
    actual=set()
    for route in app.routes:
        path=getattr(route,"path","")
        if path.startswith("/api/") and not path.startswith(("/api/auth/","/api/accounts")):
            for method in route.methods:
                actual.add((method,normalize(path)))
    assert len(expected)==116
    assert actual==expected

def test_sqlalchemy_entities_keep_all_legacy_field_names():
    from models import Accident, Battery, BatteryStation, Geofence, Maintenance, Personnel, ParkingLot, StatusLog, Vehicle, Violation, WorkOrder
    classes={"Accident":Accident,"Battery":Battery,"BatteryStation":BatteryStation,"Geofence":Geofence,"MaintenanceRecord":Maintenance,"OperationPersonnel":Personnel,"ParkingLot":ParkingLot,"StatusChangeLog":StatusLog,"Vehicle":Vehicle,"Violation":Violation,"WorkOrder":WorkOrder}
    manifest=json.loads((Path(__file__).parent/"legacy_fields.json").read_text(encoding="utf-8"))
    assert set(classes)==set(manifest)
    for entity, model in classes.items():
        assert set(manifest[entity]).issubset({column.name for column in model.__table__.columns})
