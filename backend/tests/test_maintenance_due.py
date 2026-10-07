"""Maintenance reminders use each vehicle's latest calendar-date record."""
from datetime import datetime

import pytest


@pytest.fixture(autouse=True)
def fixed_reminder_clock(monkeypatch):
    import modules.maintenance.routes as api_routes
    monkeypatch.setattr(api_routes, "now", lambda: datetime(2026, 10, 7, 10))


def record(client, headers, vehicle_id, maintenance_date, next_date):
    response = client.post("/api/maintenance", headers=headers, json={
        "vehicleId": vehicle_id, "type": "REGULAR", "maintenanceDate": maintenance_date,
        "nextMaintenanceDate": next_date,
    })
    assert response.status_code == 200, response.text
    return response.json()["data"]


def reminders(client, headers):
    response = client.get("/api/maintenance/upcoming", headers=headers)
    assert response.status_code == 200, response.text
    return response.json()["data"]


def test_new_maintenance_replaces_an_old_due_reminder_without_affecting_other_vehicles(client, admin_headers):
    record(client, admin_headers, 1, "2026-10-01", "2026-10-07")
    record(client, admin_headers, 1, "2026-10-07", "2026-11-07")
    other = record(client, admin_headers, 2, "2026-10-01", "2026-10-08")
    assert [row["id"] for row in reminders(client, admin_headers)] == [other["id"]]


def test_a_latest_record_without_next_date_clears_its_old_reminder(client, admin_headers):
    record(client, admin_headers, 1, "2026-10-01", "2026-10-07")
    record(client, admin_headers, 1, "2026-10-07", None)
    assert reminders(client, admin_headers) == []


def test_same_day_records_use_the_greatest_id_and_remind_only_once(client, admin_headers):
    record(client, admin_headers, 1, "2026-10-07", "2026-10-08")
    latest = record(client, admin_headers, 1, "2026-10-07", "2026-10-09")
    assert [row["id"] for row in reminders(client, admin_headers)] == [latest["id"]]


def test_later_inserted_historical_record_does_not_replace_a_newer_maintenance_date(client, admin_headers):
    record(client, admin_headers, 1, "2026-10-07", "2026-11-07")
    record(client, admin_headers, 1, "2026-10-01", "2026-10-07")
    assert reminders(client, admin_headers) == []
