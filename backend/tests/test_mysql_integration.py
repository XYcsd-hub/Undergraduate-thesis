"""Real local MySQL checks; collection requires the disposable database guard."""
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta
from threading import Barrier

import pytest
from alembic import command
from sqlalchemy import event, inspect, text, Text

from audit_data import collect_data_audit
from db import Base, SessionLocal, check_schema_current, engine
from init_db import migration_config
from models import Account, Battery, BatteryStation, Vehicle, Violation, WorkOrder

pytestmark = pytest.mark.skipif(engine.dialect.name != "mysql", reason="requires isolated MySQL test database")


def created(client, headers, path, data):
    response = client.post(path, headers=headers, json=data)
    assert response.status_code == 200, response.json()
    return response.json()["data"]


def simultaneous(*calls):
    barrier = Barrier(len(calls))
    def invoke(call):
        barrier.wait(timeout=10)
        return call()
    with ThreadPoolExecutor(max_workers=len(calls)) as pool:
        futures = [pool.submit(invoke, call) for call in calls]
        return [future.result(timeout=30) for future in futures]


def test_mysql_uses_case_sensitive_collation_and_preserves_unique_constraints(client, admin_headers):
    assert inspect(engine).get_table_options("vehicles").get("mysql_collate") == "utf8mb4_0900_as_cs"
    upper = client.post("/api/vehicles", headers=admin_headers, json={"vehicleNumber": "Case-EV"})
    lower = client.post("/api/vehicles", headers=admin_headers, json={"vehicleNumber": "case-ev"})
    duplicate = client.post("/api/vehicles", headers=admin_headers, json={"vehicleNumber": "Case-EV"})
    assert upper.status_code == lower.status_code == 200
    assert duplicate.status_code == 409


def test_mysql_rolls_back_multitable_battery_swap_on_midflush_failure(client, admin_headers):
    vehicle = client.get("/api/vehicles", headers=admin_headers).json()["data"][0]
    battery = created(client, admin_headers, "/api/batteries", {"batteryNumber": "ROLLBACK-BAT"})
    station = created(client, admin_headers, "/api/stations", {"stationName": "回滚测试站", "totalSlots": 2})
    assert client.post(f"/api/batteries/{battery['id']}/swap-to-vehicle", headers=admin_headers, params={"vehicleId": vehicle["id"]}).status_code == 200
    with SessionLocal.begin() as db:
        db.query(Vehicle).filter_by(id=vehicle["id"]).update({"batteryLevel": 75})
    fired = {"value": False}
    def fail_station_update(connection, cursor, statement, parameters, context, executemany):
        if "update battery_stations" in statement.lower():
            fired["value"] = True
            raise RuntimeError("forced transaction rollback")
    event.listen(engine, "before_cursor_execute", fail_station_update)
    try:
        response = client.post(f"/api/batteries/{battery['id']}/swap-to-station", headers=admin_headers, params={"stationId": station["id"]})
    finally:
        event.remove(engine, "before_cursor_execute", fail_station_update)
    assert fired["value"] is True
    assert response.status_code == 500
    assert "forced transaction rollback" not in response.text
    with SessionLocal() as db:
        assert db.get(Vehicle, vehicle["id"]).batteryLevel == 75
        assert db.get(Battery, battery["id"]).currentVehicleId == vehicle["id"]
        assert db.get(Battery, battery["id"]).stationId is None
        assert db.get(BatteryStation, station["id"]).availableBatteries == 0


def test_mysql_date_range_filters_include_both_endpoints(client, admin_headers):
    start = datetime(2026, 1, 1, 0, 0, 0)
    end = datetime(2026, 1, 2, 0, 0, 0)
    with SessionLocal.begin() as db:
        for index, created_time in enumerate((start - timedelta(seconds=1), start, end, end + timedelta(seconds=1))):
            db.add(WorkOrder(orderNumber=f"DATE-WO-{index}", type="DISPATCH", status="COMPLETED" if index == 1 else "PENDING", createTime=created_time, assignedTime=created_time, completedTime=created_time + timedelta(minutes=10) if index == 1 else None))
            db.add(Violation(violationNumber=f"DATE-VIO-{index}", type="SPEEDING", status="DETECTED", violationTime=created_time))
    response = client.get("/api/dashboard/time-analysis", headers=admin_headers, params={"start": start.isoformat(), "end": end.isoformat()})
    assert response.status_code == 200
    assert response.json()["data"] == {"totalWorkOrders": 2, "completedWorkOrders": 1, "avgCompletionTime": 10.0, "totalViolations": 2}


def test_mysql_reconnect_keeps_business_rows_without_startup_seeding(client, admin_headers):
    with SessionLocal.begin() as db:
        account = db.query(Account).filter_by(username="user1").one()
        account.name = "持久化检查"
        expected_vehicle_count = db.query(Vehicle).count()
    check_schema_current()
    engine.dispose()
    with SessionLocal() as db:
        assert db.query(Account).filter_by(username="user1").one().name == "持久化检查"
        assert db.query(Vehicle).count() == expected_vehicle_count


def test_mysql_moves_are_idempotent_and_only_explicit_charge_changes_cycles(client, admin_headers):
    vehicle = client.get("/api/vehicles", headers=admin_headers).json()["data"][0]
    battery = created(client, admin_headers, "/api/batteries", {"batteryNumber": "CYCLE-BAT", "totalChargeCycles": 100})
    station = created(client, admin_headers, "/api/stations", {"stationName": "幂等移库站", "totalSlots": 2})
    assert client.post(f"/api/batteries/{battery['id']}/swap-to-vehicle", headers=admin_headers, params={"vehicleId": vehicle["id"]}).status_code == 200
    for _ in range(2):
        response = client.post(f"/api/batteries/{battery['id']}/swap-to-station", headers=admin_headers, params={"stationId": station["id"]})
        assert response.status_code == 200
        assert response.json()["data"]["usedChargeCycles"] == 0
    assert client.get(f"/api/stations/{station['id']}", headers=admin_headers).json()["data"]["availableBatteries"] == 1
    charged = client.post(f"/api/batteries/{battery['id']}/charge-cycle", headers=admin_headers)
    assert charged.status_code == 200
    assert charged.json()["data"]["usedChargeCycles"] == 1
    assert charged.json()["data"]["healthPercentage"] == 99


def test_mysql_concurrent_assignment_of_same_person_allows_only_one_order(client, admin_headers):
    vehicle = client.get("/api/vehicles", headers=admin_headers).json()["data"][0]
    person = created(client, admin_headers, "/api/personnel", {"name": "并发值班员"})
    orders = [created(client, admin_headers, "/api/work-orders", {"type": "MAINTENANCE", "vehicleId": vehicle["id"]}) for _ in range(2)]
    responses = simultaneous(*(lambda order=order: client.post(f"/api/work-orders/{order['id']}/assign", headers=admin_headers, params={"personnelId": person["id"]}) for order in orders))
    assert sorted(response.status_code for response in responses) == [200, 409]
    with SessionLocal() as db:
        assert db.query(WorkOrder).filter_by(personnelId=person["id"], status="ASSIGNED").count() == 1
        assert db.query(WorkOrder).filter(WorkOrder.id.in_([order["id"] for order in orders]), WorkOrder.status == "PENDING").count() == 1


def test_mysql_concurrent_two_batteries_cannot_bind_same_vehicle(client, admin_headers):
    vehicle = client.get("/api/vehicles", headers=admin_headers).json()["data"][0]
    batteries = [created(client, admin_headers, "/api/batteries", {"batteryNumber": f"CONCURRENT-BAT-{index}"}) for index in range(2)]
    responses = simultaneous(*(lambda battery=battery: client.post(f"/api/batteries/{battery['id']}/swap-to-vehicle", headers=admin_headers, params={"vehicleId": vehicle["id"]}) for battery in batteries))
    assert sorted(response.status_code for response in responses) == [200, 409]
    with SessionLocal() as db:
        assert db.query(Battery).filter_by(currentVehicleId=vehicle["id"]).count() == 1
        assert db.query(Battery).filter(Battery.id.in_([battery["id"] for battery in batteries]), Battery.currentVehicleId.is_(None)).count() == 1


def test_mysql_concurrent_admin_self_demotion_keeps_one_admin(client, admin_headers):
    first = client.get("/api/auth/me", headers=admin_headers).json()["data"]
    second = created(client, admin_headers, "/api/accounts", {"username": "second_admin", "password": "local-test-secret", "role": "admin"})
    login = client.post("/api/auth/login", json={"username": "second_admin", "password": "local-test-secret"}).json()["data"]
    second_headers = {"Authorization": "Bearer " + login["token"]}
    responses = simultaneous(lambda: client.put(f"/api/accounts/{first['id']}", headers=admin_headers, json={"role": "user"}), lambda: client.put(f"/api/accounts/{second['id']}", headers=second_headers, json={"role": "user"}))
    assert sorted(response.status_code for response in responses) == [200, 409]
    with SessionLocal() as db:
        assert db.query(Account).filter_by(role="admin").count() == 1


def test_mysql_long_text_and_polygon_coordinates_are_not_truncated(client, admin_headers):
    from math import cos, sin, pi
    vehicle = client.get("/api/vehicles", headers=admin_headers).json()["data"][0]
    description = "合法长期描述" * 100
    record = created(client, admin_headers, "/api/violations", {"vehicleId": vehicle["id"], "type": "SPEEDING", "description": description})
    points = [[103 + 0.01*cos(2*pi*i/30), 30 + 0.01*sin(2*pi*i/30)] for i in range(30)]
    fence = created(client, admin_headers, "/api/geofences", {"name": "长坐标围栏", "type": "PARKING_FORBIDDEN", "coordinates": points})
    assert len(fence["coordinates"]) > 255
    with SessionLocal() as db:
        assert db.get(Violation, record["id"]).description == description
    types = {column["name"]: column["type"] for column in inspect(engine).get_columns("geofences")}
    assert isinstance(types["coordinates"], Text)


def reset_to_unmigrated_test_schema():
    import os
    database = engine.url.database or ""
    assert database.startswith("undergraduate_test_") and os.getenv("ALLOW_DATABASE_RESET") == database
    Base.metadata.drop_all(engine)
    with engine.begin() as connection:
        connection.execute(text("DROP TABLE IF EXISTS alembic_version"))


def mysql_upgrade(revision="head"):
    config = migration_config()
    with engine.connect() as connection:
        config.attributes["connection"] = connection
        command.upgrade(config, revision)
        connection.commit()


def test_mysql_real_alembic_empty_database_upgrade_does_not_create_demo_accounts():
    reset_to_unmigrated_test_schema()
    mysql_upgrade()
    check_schema_current()
    with engine.connect() as connection:
        assert connection.execute(text("SELECT COUNT(*) FROM accounts")).scalar() == 0
        assert connection.execute(text("SELECT COUNT(*) FROM vehicles")).scalar() == 0
        assert connection.execute(text("SELECT version_num FROM alembic_version")).scalar() == "0002_integrity_security"
    assert any(item["column_names"] == ["currentVehicleId"] for item in inspect(engine).get_unique_constraints("batteries"))


def test_mysql_real_legacy_upgrade_preserves_conflicts_backfills_and_revokes_sessions(client):
    reset_to_unmigrated_test_schema()
    mysql_upgrade("0001_initial_schema")
    legacy_time = datetime(2020, 1, 2, 3, 4, 5)
    with engine.begin() as connection:
        connection.execute(text("INSERT INTO vehicles(id,vehicleNumber,createTime) VALUES (1,'Legacy-EV',:created)"), {"created": legacy_time})
        connection.execute(text("INSERT INTO work_orders(id,orderNumber,vehicleNumber,type,createTime) VALUES (1,'OLD-WO','Legacy-EV','DISPATCH',:created)"), {"created": legacy_time})
        connection.execute(text("INSERT INTO violations(id,violationNumber,vehicleNumber,description) VALUES (1,'OLD-VIO','Legacy-EV','原始描述')"))
        connection.execute(text("INSERT INTO accidents(id,accidentNumber,vehicleNumber) VALUES (1,'OLD-ACC','UNMATCHED')"))
        connection.execute(text("INSERT INTO batteries(id,batteryNumber,currentVehicleId) VALUES (1,'OLD-BAT-1',1),(2,'OLD-BAT-2',1)"))
        connection.execute(text("INSERT INTO auth_sessions(id,accountId,tokenHash,revoked,createTime) VALUES (1,123,'placeholder-hash',0,:created)"), {"created": legacy_time})
    with pytest.warns(RuntimeWarning, match="重复车辆绑定"):
        mysql_upgrade()
    check_schema_current()
    with engine.connect() as connection:
        assert connection.execute(text("SELECT vehicleId,createTime,targetParkingLotId FROM work_orders")).one() == (1, legacy_time, None)
        assert connection.execute(text("SELECT vehicleId,reporterAccountId FROM violations")).one() == (1, None)
        assert connection.execute(text("SELECT vehicleId,reporterAccountId FROM accidents")).one() == (None, None)
        assert connection.execute(text("SELECT revoked,expiresAt FROM auth_sessions")).one() == (1, None)
        assert connection.execute(text("SELECT COUNT(*) FROM batteries WHERE currentVehicleId=1")).scalar() == 2
        long_description = "升级后合法长文本" * 100
        connection.execute(text("UPDATE violations SET description=:description"), {"description": long_description})
        connection.commit()
        assert connection.execute(text("SELECT description FROM violations")).scalar() == long_description
    audit = collect_data_audit()
    assert any(item["code"] == "duplicate_battery_vehicle" and item["rowIds"] == [1, 2] for item in audit["issues"])
    assert not any(item["column_names"] == ["currentVehicleId"] for item in inspect(engine).get_unique_constraints("batteries"))
    from bootstrap import create_initial_admin
    create_initial_admin(password="legacy-test-admin-secret")
    login = client.post("/api/auth/login", json={"username": "admin", "password": "legacy-test-admin-secret"})
    assert login.status_code == 200
    headers = {"Authorization": "Bearer " + login.json()["data"]["token"]}
    station = created(client, headers, "/api/stations", {"stationName": "历史核查目标站", "totalSlots": 10})
    with engine.begin() as connection:
        connection.execute(text("INSERT INTO batteries(id,batteryNumber,currentVehicleId,stationId) VALUES (3,'MISSING-SOURCE-VEHICLE',99999,NULL),(4,'MISSING-SOURCE-STATION',NULL,99999),(5,'DOUBLE-LOCATION',1,:station)"), {"station": station["id"]})
    with engine.connect() as connection:
        before = connection.execute(text("SELECT id,currentVehicleId,stationId FROM batteries ORDER BY id")).all()
        source_level = connection.execute(text("SELECT batteryLevel FROM vehicles WHERE id=1")).scalar()
    for battery_id in (1, 3, 4, 5):
        response = client.post(f"/api/batteries/{battery_id}/swap-to-station", headers=headers, params={"stationId": station["id"]})
        assert response.status_code == 409
    with engine.connect() as connection:
        assert connection.execute(text("SELECT id,currentVehicleId,stationId FROM batteries ORDER BY id")).all() == before
        assert connection.execute(text("SELECT batteryLevel FROM vehicles WHERE id=1")).scalar() == source_level
