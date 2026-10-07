"""Behavioral regressions for the October project audit, through the real API."""
import hashlib
from datetime import timedelta

import pytest
from sqlalchemy import event

from db import SessionLocal, engine
from domain import now
from models import Account, Accident, AuthSession, Battery, Vehicle, Violation, WorkOrder


def result(response):
    assert response.status_code == 200, response.text
    assert response.json()["success"], response.text
    return response.json()["data"]


def create(client, headers, resource, **data):
    return result(client.post("/api/" + resource, headers=headers, json=data))


def login(client, username="user1", password="123456"):
    return {"Authorization": "Bearer " + result(client.post("/api/auth/login", json={"username": username, "password": password}))["token"]}


def vehicle(client, headers):
    return result(client.get("/api/vehicles", headers=headers))[0]


def order(client, headers, type="BATTERY_SWAP", **extra):
    return create(client, headers, "work-orders", type=type, vehicleId=vehicle(client, headers)["id"], **extra)


def execute(client, headers, item, person=None):
    person = person or create(client, headers, "personnel", name="测试运维")
    path = f"/api/work-orders/{item['id']}"
    result(client.post(path + "/assign", headers=headers, params={"personnelId": person["id"]}))
    result(client.post(path + "/accept", headers=headers))
    result(client.post(path + "/start", headers=headers))
    return path, person


def test_permissions_cover_every_registered_business_route(client, user_headers):
    from app import app
    for route in app.routes:
        raw = getattr(route, "path", "")
        if not raw.startswith("/api/") or raw.startswith(("/api/auth/", "/api/accounts")):
            continue
        import re
        path = re.sub(r"\{[^}]+\}", "1", raw)
        resource = path.split("/")[2]
        for method in route.methods:
            permitted = method == "GET" and resource in {"vehicles", "parking-lots", "stations", "violations", "accidents"}
            if resource == "stations" and path.endswith("/statistics"):
                permitted = False
            if path in ("/api/geofences/check-point", "/api/geofences/parking-violation"):
                permitted = True
            if path in ("/api/violations", "/api/accidents") and method == "POST":
                permitted = True
            anonymous = client.request(method, path, json={} if method in ("POST", "PUT") else None)
            assert anonymous.status_code == 401, (method, path, anonymous.text)
            ordinary = client.request(method, path, headers=user_headers, json={} if method in ("POST", "PUT") else None)
            assert (ordinary.status_code != 403) == permitted, (method, path, ordinary.text)


@pytest.mark.parametrize("resource,event_type,time_field", [("accidents", "COLLISION", "accidentTime"), ("violations", "SPEEDING", "violationTime")])
def test_events_are_owned_for_lists_detail_filters_dates_and_stats(client, admin_headers, user_headers, resource, event_type, time_field):
    v = vehicle(client, admin_headers)
    result(client.post("/api/auth/register", json={"username": "second", "password": "abcdef"}))
    other = login(client, "second", "abcdef")
    mine = create(client, user_headers, resource, vehicleId=v["id"], type=event_type, **{time_field: "2026-10-07T09:00:00+08:00"})
    theirs = create(client, other, resource, vehicleId=v["id"], type=event_type, **{time_field: "2026-10-07T09:00:00+08:00"})
    prefix = "/api/" + resource
    for suffix in ("", f"/vehicle/{v['id']}", "/status/" + mine["status"]):
        records = result(client.get(prefix + suffix, headers=user_headers))
        assert [r["id"] for r in records] == [mine["id"]]
    assert client.get(prefix + f"/{theirs['id']}", headers=user_headers).status_code == 404
    number_key = "accidentNumber" if resource == "accidents" else "violationNumber"
    assert client.get(prefix + "/number/" + theirs[number_key], headers=user_headers).status_code == 404
    records = result(client.get(prefix + "/date-range", headers=user_headers, params={"start": "2026-10-07T00:00:00+08:00", "end": "2026-10-07T23:59:59+08:00"}))
    assert [r["id"] for r in records] == [mine["id"]]
    assert result(client.get(prefix + "/statistics", headers=user_headers)) == {event_type: 1}
    assert len(result(client.get(prefix, headers=admin_headers))) == 2
    with SessionLocal.begin() as db:
        model = Accident if resource == "accidents" else Violation
        db.get(model, mine["id"]).reporterAccountId = None
    assert result(client.get(prefix, headers=user_headers)) == []


@pytest.mark.parametrize("injected", [{"status": "CLOSED"}, {"reporterAccountId": 1}, {"handlingResult": "已处理"}, {"insuranceProcessed": True}, {"accidentNumber": "FORGED"}])
def test_event_report_cannot_set_management_fields(client, user_headers, injected):
    response = client.post("/api/accidents", headers=user_headers, json={"type": "COLLISION", "vehicleId": 1, **injected})
    assert response.status_code == 400


@pytest.mark.parametrize("fields", [{"batteryLevel": -1}, {"latitude": 999, "longitude": 0}, {"latitude": 30}, {"latitude": True, "longitude": False}, {"latitude": "30", "longitude": "100"}, {"parkingLotId": 999999}, {"status": "SCRAPPED"}, {"vehicleNumber": "<img>"}, {"vehicleNumber": ""}, {"batteryLevel": True}])
def test_invalid_vehicle_input_is_rejected_without_rows(client, admin_headers, fields):
    before = result(client.get("/api/vehicles", headers=admin_headers))
    response = client.post("/api/vehicles", headers=admin_headers, json={"vehicleNumber": "VALID-3", **fields})
    assert response.status_code in (400, 404)
    assert result(client.get("/api/vehicles", headers=admin_headers)) == before


def test_dispatch_requires_a_known_source_parking_lot(client, admin_headers):
    unassigned = create(client, admin_headers, "vehicles", vehicleNumber="NO-LOT")
    target = result(client.get("/api/parking-lots", headers=admin_headers))[0]
    response = client.post("/api/work-orders", headers=admin_headers, json={
        "vehicleId": unassigned["id"], "type": "DISPATCH", "targetParkingLotId": target["id"]})
    assert response.status_code == 400
    assert result(client.get("/api/work-orders", headers=admin_headers)) == []


def test_last_admin_and_expiry_are_enforced(client, admin_headers, user_headers):
    admin = result(client.get("/api/auth/me", headers=admin_headers))
    for method, body in (("put", {"role": "user"}), ("delete", None)):
        kwargs = {"headers": admin_headers}
        if body is not None:
            kwargs["json"] = body
        assert getattr(client, method)(f"/api/accounts/{admin['id']}", **kwargs).status_code == 409
    assert client.put(f"/api/accounts/{admin['id']}", headers=admin_headers, json={"role": "owner"}).status_code == 400
    token_hash = hashlib.sha256(user_headers["Authorization"][7:].encode()).hexdigest()
    with SessionLocal.begin() as db:
        db.query(AuthSession).filter_by(tokenHash=token_hash).one().expiresAt = now() - timedelta(seconds=1)
    assert client.get("/api/auth/me", headers=user_headers).status_code == 401
    second = create(client, admin_headers, "accounts", username="admin2", password="abcdef", role="admin")
    assert client.put(f"/api/accounts/{admin['id']}", headers=admin_headers, json={"role": "user"}).status_code == 200
    assert client.get("/api/accounts", headers=admin_headers).status_code == 403
    assert second["role"] == "admin"


def test_work_order_transitions_occupancy_and_terminal_protection(client, admin_headers):
    h = admin_headers
    first, second = order(client, h), order(client, h)
    person = create(client, h, "personnel", name="单人单工单")
    path = f"/api/work-orders/{first['id']}"
    assert client.post(path + "/complete", headers=h).status_code == 409
    assert client.delete(path, headers=h).status_code == 409
    result(client.post(path + "/assign", headers=h, params={"personnelId": person["id"]}))
    assert client.post(f"/api/work-orders/{second['id']}/assign", headers=h, params={"personnelId": person["id"]}).status_code == 409
    assert client.put(f"/api/personnel/{person['id']}/status", headers=h, params={"status": "AVAILABLE"}).status_code == 409
    result(client.post(path + "/cancel", headers=h))
    assert result(client.get(f"/api/personnel/{person['id']}", headers=h))["status"] == "AVAILABLE"
    assert client.post(path + "/accept", headers=h).status_code == 409
    path2, _ = execute(client, h, second, person)
    assert client.post(path2 + "/cancel", headers=h).status_code == 409
    result(client.post(path2 + "/exception", headers=h, params={"reason": "现场故障"}))
    assert result(client.get(f"/api/personnel/{person['id']}", headers=h))["status"] == "AVAILABLE"
    assert client.post(path2 + "/start", headers=h).status_code == 409


def test_work_order_reassignment_releases_original_person(client, admin_headers):
    h = admin_headers
    item = order(client, h)
    a = create(client, h, "personnel", name="甲")
    b = create(client, h, "personnel", name="乙")
    path = f"/api/work-orders/{item['id']}/assign"
    result(client.post(path, headers=h, params={"personnelId": a["id"]}))
    result(client.post(path, headers=h, params={"personnelId": b["id"]}))
    assert result(client.get(f"/api/personnel/{a['id']}", headers=h))["status"] == "AVAILABLE"
    assert result(client.get(f"/api/personnel/{b['id']}", headers=h))["status"] == "BUSY"


def test_vehicle_linkage_dispatch_and_number_compatibility(client, admin_headers):
    h = admin_headers
    v = vehicle(client, h)
    result(client.put(f"/api/vehicles/{v['id']}", headers=h, json={"batteryLevel": 18}))
    item = create(client, h, "work-orders", type="BATTERY_SWAP", vehicleNumber=v["vehicleNumber"])
    assert item["vehicleId"] == v["id"]
    path, _ = execute(client, h, item)
    result(client.post(path + "/complete", headers=h))
    assert result(client.get(f"/api/vehicles/{v['id']}", headers=h))["batteryLevel"] == 100
    assert client.post(path + "/complete", headers=h).status_code == 409
    lots = result(client.get("/api/parking-lots", headers=h))
    target = lots[1]
    dispatch = order(client, h, "DISPATCH", targetParkingLotId=target["id"])
    assert dispatch["sourceParkingLotId"] == v["parkingLotId"]
    path, _ = execute(client, h, dispatch)
    result(client.post(path + "/complete", headers=h))
    moved = result(client.get(f"/api/vehicles/{v['id']}", headers=h))
    assert moved["parkingLotId"] == target["id"]
    assert result(client.get(f"/api/parking-lots/{target['id']}", headers=h))["occupiedSpaces"] == 1
    assert client.post("/api/work-orders", headers=h, json={"type": "BATTERY_SWAP", "vehicleId": v["id"], "vehicleNumber": "WRONG"}).status_code == 400


def test_battery_location_idempotency_capacity_and_inventory(client, admin_headers):
    h = admin_headers
    v = vehicle(client, h)
    a = create(client, h, "batteries", batteryNumber="B-A")
    b = create(client, h, "batteries", batteryNumber="B-B")
    one = create(client, h, "stations", stationName="一号站", totalSlots=1)
    two = create(client, h, "stations", stationName="二号站", totalSlots=1)
    def station(battery, target):
        return client.post(f"/api/batteries/{battery['id']}/swap-to-station", headers=h, params={"stationId": target["id"]})
    result(station(a, one))
    result(station(a, one))
    assert result(client.get(f"/api/stations/{one['id']}", headers=h))["availableBatteries"] == 1
    assert station(b, one).status_code == 409
    result(station(a, two))
    assert result(client.get(f"/api/stations/{one['id']}", headers=h))["availableBatteries"] == 0
    moved = result(client.post(f"/api/batteries/{a['id']}/swap-to-vehicle", headers=h, params={"vehicleId": v["id"]}))
    assert moved["usedChargeCycles"] == 0
    assert result(client.get(f"/api/stations/{two['id']}", headers=h))["availableBatteries"] == 0
    assert client.post(f"/api/batteries/{b['id']}/swap-to-vehicle", headers=h, params={"vehicleId": v["id"]}).status_code == 409
    result(station(a, one))
    charged = result(client.post(f"/api/batteries/{a['id']}/charge-cycle", headers=h))
    assert charged["usedChargeCycles"] == 1 and charged["healthPercentage"] == 99.5
    assert client.delete(f"/api/stations/{one['id']}", headers=h).status_code == 409


def test_date_contract_edit_roundtrip_long_text_and_partial_update(client, admin_headers):
    h = admin_headers
    p = create(client, h, "personnel", name="日期测试", joinDate="2026-10-07")
    p = result(client.put(f"/api/personnel/{p['id']}", headers=h, json={"joinDate": "2026-10-08"}))
    assert p["name"] == "日期测试" and p["joinDate"] == "2026-10-08"
    v = create(client, h, "vehicles", vehicleNumber="DATE-1", deploymentTime="2026-10-07T01:00:00Z")
    assert v["deploymentTime"] == "2026-10-07T09:00:00+08:00"
    for _ in range(3):
        v = result(client.put(f"/api/vehicles/{v['id']}", headers=h, json={"deploymentTime": v["deploymentTime"]}))
        assert v["deploymentTime"] == "2026-10-07T09:00:00+08:00"
    record = create(client, h, "maintenance", vehicleId=v["id"], type="REGULAR", description="维保说明" * 100,
                    maintenanceDate="2026-10-07", nextMaintenanceDate="2026-10-14")
    assert record["maintenanceDate"] == "2026-10-07"
    assert len(record["description"]) == 400
    records = result(client.get(f"/api/maintenance/vehicle/{v['id']}", headers=h))
    assert records[0]["id"] == record["id"]
    assert client.put(f"/api/maintenance/{record['id']}", headers=h, json={"nextMaintenanceDate": "2026-10-06"}).status_code == 400


def test_polygon_circle_boundaries_and_scoped_statistics(client, admin_headers):
    h = admin_headers
    polygon = create(client, h, "geofences", name="多边形", type="PARKING_FORBIDDEN", coordinates=[[103,30],[104,30],[104,31],[103,31]])
    for lat, lon, expected in ((30.5,103.5,True),(30,103,True),(32,103,False)):
        found = result(client.get("/api/geofences/check-point", headers=h, params={"latitude":lat,"longitude":lon}))
        assert any(g["id"] == polygon["id"] for g in found) == expected
    for lat, lon in ((30.5,103.5),(32,103)):
        create(client,h,"violations",vehicleId=vehicle(client,h)["id"],type="SPEEDING",latitude=lat,longitude=lon)
    assert result(client.get(f"/api/geofences/{polygon['id']}/statistics",headers=h))["totalViolations"] == 1
    assert client.post("/api/geofences",headers=h,json={"name":"自交","type":"PARKING_FORBIDDEN","coordinates":[[103,30],[104,31],[103,31],[104,30]]}).status_code == 400


def test_completion_statistics_and_empty_prediction(client, admin_headers):
    h=admin_headers
    with SessionLocal.begin() as db:
        for number,status in (("DONE","COMPLETED"),("WAIT","PENDING"),("CANCEL","CANCELLED")):
            db.add(WorkOrder(orderNumber=number,type="BATTERY_SWAP",status=status,createTime=now()-timedelta(days=1),
                             assignedTime=now()-timedelta(minutes=10), completedTime=now() if status=="COMPLETED" else None))
    stats=result(client.get("/api/dashboard/stats",headers=h))
    assert stats["completedWorkOrdersToday"]==1 and stats["totalBatterySwaps"]==1
    empty=result(client.get("/api/parking-lots",headers=h))[1]
    prediction=result(client.get("/api/dashboard/predict",headers=h,params={"area":empty["id"]}))
    assert prediction["method"]=="规则估算" and "暂无车辆" in prediction["recommendation"]
    assert client.get("/api/dashboard/predict",headers=h,params={"area":empty["id"],"hoursAhead":-1}).status_code==400


def test_error_response_and_logs_do_not_expose_exception_contents(client, admin_headers, caplog):
    marker="sensitive-passwordHash-DO-NOT-LEAK"
    def fail_insert(connection,cursor,statement,parameters,context,executemany):
        if "insert into vehicles" in statement.lower():
            raise RuntimeError(marker)
    event.listen(engine,"before_cursor_execute",fail_insert)
    try:
        response=client.post("/api/vehicles",headers=admin_headers,json={"vehicleNumber":"ERROR-1"})
    finally:
        event.remove(engine,"before_cursor_execute",fail_insert)
    assert response.status_code==500
    assert marker not in response.text and marker not in caplog.text
    assert "错误编号" in response.json()["message"]
    assert len(result(client.get("/api/vehicles",headers=admin_headers)))==2
