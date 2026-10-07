"""Read-only legacy data report. Never repairs, deletes, assigns or shifts rows."""
import argparse
import json
from collections import defaultdict
from sqlalchemy import MetaData, Table, inspect, select
from db import engine

READ_FIELDS = {
    "accounts": ("id", "role"),
    "vehicles": ("id", "vehicleNumber", "parkingLotId"),
    "parking_lots": ("id", "totalSpaces"),
    "work_orders": ("id", "type", "status", "vehicleId", "vehicleNumber", "personnelId", "sourceParkingLotId", "targetParkingLotId"),
    "batteries": ("id", "currentVehicleId", "currentVehicleNumber", "stationId"),
    "battery_stations": ("id",),
    "operation_personnel": ("id", "status"),
    "violations": ("id", "vehicleId", "vehicleNumber", "reporterAccountId", "workOrderId"),
    "accidents": ("id", "vehicleId", "vehicleNumber", "reporterAccountId", "workOrderId"),
    "maintenance_records": ("id", "vehicleId", "vehicleNumber"),
    "auth_sessions": ("id", "revoked", "expiresAt"),
}

def _collect(connection):
    inspector = inspect(connection)
    table_names = set(inspector.get_table_names())
    data = {}
    for name, wanted in READ_FIELDS.items():
        if name not in table_names:
            data[name] = []
            continue
        table = Table(name, MetaData(), autoload_with=connection)
        columns = [table.c[field] for field in wanted if field in table.c]
        data[name] = [dict(row) for row in connection.execute(select(*columns)).mappings()]
    issues = []
    def add(code, table, row_ids, **details):
        if row_ids:
            issues.append({"code": code, "table": table, "rowIds": sorted(row_ids), **details})
    vehicles = {row["id"]: row for row in data["vehicles"]}
    accounts = {row["id"] for row in data["accounts"]}
    lots = {row["id"]: row for row in data["parking_lots"]}
    stations = {row["id"] for row in data["battery_stations"]}
    personnel = {row["id"]: row for row in data["operation_personnel"]}
    orders = {row["id"]: row for row in data["work_orders"]}
    for table, id_field, number_field in (
        ("work_orders", "vehicleId", "vehicleNumber"), ("violations", "vehicleId", "vehicleNumber"),
        ("accidents", "vehicleId", "vehicleNumber"), ("maintenance_records", "vehicleId", "vehicleNumber"),
        ("batteries", "currentVehicleId", "currentVehicleNumber"),
    ):
        add("unresolved_vehicle_reference", table, [row["id"] for row in data[table] if row.get(number_field) and not row.get(id_field)])
        add("missing_vehicle", table, [row["id"] for row in data[table] if row.get(id_field) is not None and row[id_field] not in vehicles])
        add("vehicle_number_mismatch", table, [row["id"] for row in data[table] if row.get(id_field) in vehicles and row.get(number_field) and row[number_field] != vehicles[row[id_field]]["vehicleNumber"]])
    bindings = defaultdict(list)
    for row in data["batteries"]:
        if row["currentVehicleId"] is not None:
            bindings[row["currentVehicleId"]].append(row["id"])
    for vehicle_id, battery_ids in sorted(bindings.items()):
        add("duplicate_battery_vehicle", "batteries", battery_ids if len(battery_ids) > 1 else [], vehicleId=vehicle_id)
    add("battery_has_two_locations", "batteries", [row["id"] for row in data["batteries"] if row["currentVehicleId"] is not None and row["stationId"] is not None])
    add("missing_station", "batteries", [row["id"] for row in data["batteries"] if row["stationId"] is not None and row["stationId"] not in stations])
    add("missing_parking_lot", "vehicles", [row["id"] for row in data["vehicles"] if row["parkingLotId"] is not None and row["parkingLotId"] not in lots])
    for lot_id, lot in lots.items():
        vehicle_ids = [row["id"] for row in data["vehicles"] if row["parkingLotId"] == lot_id]
        if lot["totalSpaces"] is not None and len(vehicle_ids) > lot["totalSpaces"]:
            add("parking_lot_over_capacity", "vehicles", vehicle_ids, parkingLotId=lot_id)
    for table in ("violations", "accidents"):
        add("legacy_event_without_reporter", table, [row["id"] for row in data[table] if row.get("reporterAccountId") is None])
        add("missing_reporter_account", table, [row["id"] for row in data[table] if row.get("reporterAccountId") is not None and row["reporterAccountId"] not in accounts])
        add("missing_work_order", table, [row["id"] for row in data[table] if row["workOrderId"] is not None and row["workOrderId"] not in orders])
    add("dispatch_without_verified_destination", "work_orders", [row["id"] for row in data["work_orders"] if row["type"] == "DISPATCH" and row.get("targetParkingLotId") not in lots])
    add("missing_personnel", "work_orders", [row["id"] for row in data["work_orders"] if row["personnelId"] is not None and row["personnelId"] not in personnel])
    active_personnel = {row["personnelId"] for row in data["work_orders"] if row["status"] in {"ASSIGNED", "ACCEPTED", "EXECUTING"}}
    add("busy_personnel_without_active_order", "operation_personnel", [row["id"] for row in data["operation_personnel"] if row["status"] == "BUSY" and row["id"] not in active_personnel])
    add("invalid_account_role", "accounts", [row["id"] for row in data["accounts"] if row["role"] not in {"admin", "user"}])
    add("active_session_without_expiry", "auth_sessions", [row["id"] for row in data["auth_sessions"] if not row["revoked"] and row.get("expiresAt") is None])
    return {"readOnly": True, "missingTables": sorted(set(READ_FIELDS) - table_names), "issueCount": len(issues), "issues": issues}

def collect_data_audit(bind=None):
    bind = bind or engine
    if hasattr(bind, "connect"):
        with bind.connect() as connection:
            return _collect(connection)
    return _collect(bind)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="只读核查历史数据冲突；仅输出记录ID，不输出凭据或描述全文")
    parser.parse_args()
    try:
        print(json.dumps(collect_data_audit(), ensure_ascii=False, indent=2))
    except Exception:
        raise SystemExit("只读核查失败，请检查本机数据库配置；没有修改任何业务记录") from None
