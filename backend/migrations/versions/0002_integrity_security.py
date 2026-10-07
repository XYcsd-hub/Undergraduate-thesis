"""Add ownership, expiring sessions, dispatch references and durable text fields.

Historical rows are preserved. Only missing vehicle IDs with an exact, unique
number match are backfilled; ambiguous ownership and timestamps are untouched.
"""
import warnings
from alembic import op
import sqlalchemy as sa

revision = "0002_integrity_security"
down_revision = "0001_initial_schema"
branch_labels = None
depends_on = None

NEW_COLUMNS = {
    "work_orders": {"sourceParkingLotId": sa.BigInteger().with_variant(sa.Integer(), "sqlite"), "targetParkingLotId": sa.BigInteger().with_variant(sa.Integer(), "sqlite")},
    "violations": {"reporterAccountId": sa.BigInteger().with_variant(sa.Integer(), "sqlite")},
    "accidents": {"reporterAccountId": sa.BigInteger().with_variant(sa.Integer(), "sqlite")},
    "auth_sessions": {"expiresAt": sa.DateTime()},
}
TEXT_COLUMNS = {
    "work_orders": ("description", "exceptionReason", "evaluation"),
    "geofences": ("coordinates", "description"),
    "violations": ("evidence", "description", "handlingResult"),
    "accidents": ("description", "causeAnalysis", "damageAssessment", "handlingResult"),
    "maintenance_records": ("description",),
    "parking_lots": ("description",),
    "status_change_logs": ("changeReason",),
}
INDEX_FIELDS = {
    "vehicles": ("parkingLotId", "status"),
    "work_orders": ("vehicleId", "personnelId", "status", "createTime", "completedTime", "sourceParkingLotId", "targetParkingLotId"),
    "batteries": ("stationId", "currentVehicleId"),
    "operation_personnel": ("status", "operationArea"),
    "violations": ("vehicleId", "reporterAccountId", "violationTime", "workOrderId"),
    "accidents": ("vehicleId", "reporterAccountId", "accidentTime", "workOrderId"),
    "maintenance_records": ("vehicleId", "maintenanceDate"),
    "status_change_logs": ("entityId", "vehicleNumber", "changeTime"),
    "auth_sessions": ("accountId", "tokenHash", "expiresAt"),
}

def reflected(table):
    return sa.Table(table, sa.MetaData(), autoload_with=op.get_bind())

def backfill_vehicle_references():
    bind = op.get_bind()
    vehicles = reflected("vehicles")
    exact_matches = {}
    for vehicle_id, number in bind.execute(sa.select(vehicles.c.id, vehicles.c.vehicleNumber)):
        exact_matches.setdefault(number, []).append(vehicle_id)
    for table_name, id_field, number_field in (
        ("work_orders", "vehicleId", "vehicleNumber"),
        ("violations", "vehicleId", "vehicleNumber"),
        ("accidents", "vehicleId", "vehicleNumber"),
        ("maintenance_records", "vehicleId", "vehicleNumber"),
        ("batteries", "currentVehicleId", "currentVehicleNumber"),
    ):
        table = reflected(table_name)
        rows = bind.execute(sa.select(table.c.id, table.c[number_field]).where(table.c[id_field].is_(None))).all()
        for row_id, number in rows:
            matches = exact_matches.get(number, [])
            if len(matches) == 1:
                bind.execute(table.update().where(table.c.id == row_id).values({id_field: matches[0]}))

def upgrade():
    bind = op.get_bind()
    for table_name, additions in NEW_COLUMNS.items():
        existing = {column["name"] for column in sa.inspect(bind).get_columns(table_name)}
        for name, column_type in additions.items():
            if name not in existing:
                op.add_column(table_name, sa.Column(name, column_type, nullable=True))
    for table_name, columns in TEXT_COLUMNS.items():
        existing = {column["name"]: column for column in sa.inspect(bind).get_columns(table_name)}
        with op.batch_alter_table(table_name) as batch:
            for name in columns:
                if not isinstance(existing[name]["type"], sa.Text):
                    batch.alter_column(name, existing_type=existing[name]["type"], type_=sa.Text(), existing_nullable=existing[name]["nullable"])
    sessions = reflected("auth_sessions")
    bind.execute(sessions.update().values(revoked=True))
    settings = reflected("app_settings")
    if not bind.execute(sa.select(settings.c.id).where(settings.c.settingKey == "business_write_lock")).first():
        bind.execute(settings.insert().values(settingKey="business_write_lock", settingValue="true"))
    backfill_vehicle_references()
    for table_name, fields in INDEX_FIELDS.items():
        existing_names = {index["name"] for index in sa.inspect(bind).get_indexes(table_name)}
        for field in fields:
            name = f"ix_{table_name}_{field}"
            if name not in existing_names:
                op.create_index(name, table_name, [field], unique=False)
    batteries = reflected("batteries")
    duplicates = bind.execute(
        sa.select(batteries.c.currentVehicleId).where(batteries.c.currentVehicleId.is_not(None))
        .group_by(batteries.c.currentVehicleId).having(sa.func.count() > 1)
    ).first()
    existing_unique = sa.inspect(bind).get_unique_constraints("batteries")
    already_unique = any(item.get("column_names") == ["currentVehicleId"] for item in existing_unique)
    if duplicates:
        warnings.warn("历史电池存在重复车辆绑定，已保留全部记录，暂不添加唯一约束；请运行 audit_data.py 只读检查", RuntimeWarning)
    elif not already_unique:
        with op.batch_alter_table("batteries") as batch:
            batch.create_unique_constraint("uq_batteries_current_vehicle", ["currentVehicleId"])

def downgrade():
    raise RuntimeError("0002 包含会话撤销和长期文本迁移，不支持自动降级；请使用已验证的数据库备份恢复")
