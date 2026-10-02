from datetime import datetime, timedelta

import pytest
from sqlalchemy import event, inspect

from db import SessionLocal, engine
from models import Account, Battery, BatteryStation, Vehicle, Violation, WorkOrder


pytestmark = pytest.mark.skipif(engine.dialect.name != "mysql", reason="requires isolated MySQL test database")


def test_mysql_uses_case_sensitive_collation_and_preserves_unique_constraints(client, admin_headers):
    options = inspect(engine).get_table_options("vehicles")
    assert options.get("mysql_collate") == "utf8mb4_0900_as_cs"

    upper = client.post("/api/vehicles", headers=admin_headers, json={"vehicleNumber": "Case-EV"})
    lower = client.post("/api/vehicles", headers=admin_headers, json={"vehicleNumber": "case-ev"})
    duplicate = client.post("/api/vehicles", headers=admin_headers, json={"vehicleNumber": "Case-EV"})
    assert upper.json()["success"] is True
    assert lower.json()["success"] is True
    assert duplicate.json()["success"] is False


def test_mysql_rolls_back_multitable_battery_swap_on_midflush_failure(client, admin_headers):
    vehicle = client.get("/api/vehicles", headers=admin_headers).json()["data"][0]
    battery = client.post(
        "/api/batteries",
        headers=admin_headers,
        json={"batteryNumber": "ROLLBACK-BAT", "currentVehicleId": vehicle["id"]},
    ).json()["data"]
    station = client.post(
        "/api/stations",
        headers=admin_headers,
        json={"stationName": "回滚测试站", "totalBatteries": 2},
    ).json()["data"]
    with SessionLocal() as db:
        db.query(Vehicle).filter_by(id=vehicle["id"]).update({"batteryLevel": 75})
        db.commit()

    fired = {"value": False}

    def fail_station_update(connection, cursor, statement, parameters, context, executemany):
        if "update battery_stations" in statement.lower():
            fired["value"] = True
            raise RuntimeError("forced transaction rollback")

    event.listen(engine, "before_cursor_execute", fail_station_update)
    try:
        client.post(
            f"/api/batteries/{battery['id']}/swap-to-station",
            headers=admin_headers,
            params={"stationId": station["id"]},
        )
    finally:
        event.remove(engine, "before_cursor_execute", fail_station_update)

    assert fired["value"] is True
    with SessionLocal() as db:
        assert db.get(Vehicle, vehicle["id"]).batteryLevel == 75
        assert db.get(Battery, battery["id"]).currentVehicleId == vehicle["id"]
        assert db.get(BatteryStation, station["id"]).availableBatteries == 2


def test_mysql_date_range_filters_include_both_endpoints(client, admin_headers):
    start = datetime(2026, 1, 1, 0, 0, 0)
    end = datetime(2026, 1, 2, 0, 0, 0)
    with SessionLocal() as db:
        for index, created in enumerate((start - timedelta(seconds=1), start, end, end + timedelta(seconds=1))):
            db.add(
                WorkOrder(
                    orderNumber=f"DATE-WO-{index}",
                    type="DISPATCH",
                    status="COMPLETED" if index == 1 else "PENDING",
                    createTime=created,
                    assignedTime=created,
                    completedTime=created + timedelta(minutes=10) if index == 1 else None,
                )
            )
            db.add(
                Violation(
                    violationNumber=f"DATE-VIO-{index}",
                    type="SPEEDING",
                    status="DETECTED",
                    violationTime=created,
                )
            )
        db.commit()

    response = client.get(
        "/api/dashboard/time-analysis",
        headers=admin_headers,
        params={"start": start.isoformat(), "end": end.isoformat()},
    )
    assert response.status_code == 200
    assert response.json()["data"] == {
        "totalWorkOrders": 2,
        "completedWorkOrders": 1,
        "avgCompletionTime": 10.0,
        "totalViolations": 2,
    }


def test_mysql_reconnect_keeps_business_rows_and_does_not_reseed_changes(client, admin_headers):
    with SessionLocal() as db:
        account = db.query(Account).filter_by(username="user1").one()
        account.name = "持久化检查"
        db.commit()
        expected_vehicle_count = db.query(Vehicle).count()

    from app import initialize_defaults

    initialize_defaults()
    engine.dispose()

    with SessionLocal() as db:
        assert db.query(Account).filter_by(username="user1").one().name == "持久化检查"
        assert db.query(Vehicle).count() == expected_vehicle_count
