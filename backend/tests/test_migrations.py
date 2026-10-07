"""Exercise real Alembic upgrades on independent temporary SQLite databases."""
import pytest
from alembic import command
from sqlalchemy import create_engine, inspect, text, Text
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import sessionmaker
from audit_data import collect_data_audit
from db import check_schema_current
from init_db import migration_config

def migrate(bind, revision="head"):
    config = migration_config()
    with bind.connect() as connection:
        config.attributes["connection"] = connection
        command.upgrade(config, revision)
        connection.commit()

@pytest.fixture
def independent_engine(tmp_path):
    bind = create_engine("sqlite:///" + (tmp_path / "isolated_migration_test.db").as_posix(), hide_parameters=True)
    yield bind
    bind.dispose()

def test_startup_check_does_not_create_uninitialized_tables(independent_engine):
    with pytest.raises(RuntimeError, match="尚未初始化"):
        check_schema_current(independent_engine)
    assert inspect(independent_engine).get_table_names() == []

def test_frozen_baseline_and_real_upgrade_keep_existing_rows(independent_engine):
    migrate(independent_engine, "0001_initial_schema")
    inspector = inspect(independent_engine)
    assert "reporterAccountId" not in {item["name"] for item in inspector.get_columns("accidents")}
    assert "expiresAt" not in {item["name"] for item in inspector.get_columns("auth_sessions")}
    with independent_engine.begin() as connection:
        connection.execute(text("INSERT INTO vehicles(id,vehicleNumber,createTime) VALUES (1,'EXACT-01','2020-01-02 03:04:05')"))
        connection.execute(text("INSERT INTO work_orders(id,orderNumber,vehicleNumber,type,createTime) VALUES (1,'OLD-WO','EXACT-01','DISPATCH','2020-01-02 03:04:05')"))
        connection.execute(text("INSERT INTO violations(id,violationNumber,vehicleNumber,description) VALUES (1,'OLD-VIO','MISSING-01','原描述')"))
        connection.execute(text("INSERT INTO accidents(id,accidentNumber,vehicleNumber) VALUES (1,'OLD-ACC','EXACT-01')"))
        connection.execute(text("INSERT INTO maintenance_records(id,vehicleNumber) VALUES (1,'EXACT-01')"))
        connection.execute(text("INSERT INTO auth_sessions(id,accountId,tokenHash,revoked,createTime) VALUES (1,123,'placeholder-hash',0,'2020-01-02 03:04:05')"))
    migrate(independent_engine)
    check_schema_current(independent_engine)
    with independent_engine.connect() as connection:
        assert connection.execute(text("SELECT vehicleId,createTime,sourceParkingLotId,targetParkingLotId FROM work_orders")).one() == (1, "2020-01-02 03:04:05", None, None)
        assert connection.execute(text("SELECT vehicleId,reporterAccountId FROM accidents")).one() == (1, None)
        assert connection.execute(text("SELECT vehicleId,description,reporterAccountId FROM violations")).one() == (None, "原描述", None)
        assert connection.execute(text("SELECT vehicleId FROM maintenance_records")).scalar() == 1
        assert connection.execute(text("SELECT revoked,expiresAt FROM auth_sessions")).one() == (1, None)
        long_text = "合法长期描述" * 100
        connection.execute(text("UPDATE violations SET description=:description"), {"description": long_text})
        connection.commit()
        assert connection.execute(text("SELECT description FROM violations")).scalar() == long_text
    columns = {item["name"]: item for item in inspect(independent_engine).get_columns("violations")}
    assert isinstance(columns["description"]["type"], Text)

def test_migration_preserves_conflicting_battery_bindings_and_audit_is_read_only(independent_engine):
    migrate(independent_engine, "0001_initial_schema")
    with independent_engine.begin() as connection:
        connection.execute(text("INSERT INTO vehicles(id,vehicleNumber) VALUES (1,'OLD-VEHICLE')"))
        connection.execute(text("INSERT INTO batteries(id,batteryNumber,currentVehicleId) VALUES (1,'OLD-BAT-1',1),(2,'OLD-BAT-2',1)"))
    with pytest.warns(RuntimeWarning, match="重复车辆绑定"):
        migrate(independent_engine)
    before = collect_data_audit(independent_engine)
    duplicate = next(item for item in before["issues"] if item["code"] == "duplicate_battery_vehicle")
    assert duplicate["rowIds"] == [1, 2]
    assert collect_data_audit(independent_engine) == before
    with independent_engine.connect() as connection:
        assert connection.execute(text("SELECT id,currentVehicleId FROM batteries ORDER BY id")).all() == [(1, 1), (2, 1)]
    assert not any(item["column_names"] == ["currentVehicleId"] for item in inspect(independent_engine).get_unique_constraints("batteries"))

def test_clean_upgrade_enforces_one_battery_per_vehicle(independent_engine):
    migrate(independent_engine)
    with independent_engine.begin() as connection:
        connection.execute(text("INSERT INTO batteries(batteryNumber,currentVehicleId) VALUES ('BAT-ONE',1)"))
    with pytest.raises(IntegrityError):
        with independent_engine.begin() as connection:
            connection.execute(text("INSERT INTO batteries(batteryNumber,currentVehicleId) VALUES ('BAT-TWO',1)"))

def test_backfill_is_exact_and_preserves_existing_conflicting_links(independent_engine):
    migrate(independent_engine, "0001_initial_schema")
    with independent_engine.begin() as connection:
        connection.execute(text("INSERT INTO vehicles(id,vehicleNumber) VALUES (1,'Case-EV'),(2,'case-ev')"))
        connection.execute(text("INSERT INTO accidents(id,accidentNumber,vehicleNumber,vehicleId) VALUES (1,'CASE-LOW','case-ev',NULL),(2,'CASE-MISS','CASE-EV',NULL),(3,'CASE-CONFLICT','Case-EV',2)"))
    migrate(independent_engine)
    with independent_engine.connect() as connection:
        assert connection.execute(text("SELECT id,vehicleId FROM accidents ORDER BY id")).all() == [(1, 2), (2, None), (3, 2)]
    mismatches = [item for item in collect_data_audit(independent_engine)["issues"] if item["code"] == "vehicle_number_mismatch"]
    assert mismatches == [{"code": "vehicle_number_mismatch", "table": "accidents", "rowIds": [3]}]

def test_bootstrap_and_demo_seed_are_explicit_and_do_not_recreate_deleted_data(independent_engine, monkeypatch):
    migrate(independent_engine)
    import bootstrap
    import seed_demo
    factory = sessionmaker(bind=independent_engine, expire_on_commit=False)
    for module in (bootstrap, seed_demo):
        monkeypatch.setattr(module, "SessionLocal", factory)
        monkeypatch.setattr(module, "check_schema_current", lambda: check_schema_current(independent_engine))
    with independent_engine.connect() as connection:
        assert connection.execute(text("SELECT COUNT(*) FROM accounts")).scalar() == 0
        assert connection.execute(text("SELECT COUNT(*) FROM vehicles")).scalar() == 0
    bootstrap.create_initial_admin(password="local-test-admin-secret")
    with pytest.raises(ValueError, match="已经存在"):
        bootstrap.create_initial_admin(password="another-local-admin-secret")
    assert seed_demo.seed_demo_assets() is True
    with independent_engine.begin() as connection:
        connection.execute(text("DELETE FROM vehicles"))
    assert seed_demo.seed_demo_assets() is False
    with independent_engine.connect() as connection:
        assert connection.execute(text("SELECT COUNT(*) FROM vehicles")).scalar() == 0
        assert connection.execute(text("SELECT COUNT(*) FROM accounts WHERE role='admin'")).scalar() == 1
