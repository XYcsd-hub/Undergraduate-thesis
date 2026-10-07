"""Explicit, idempotent sample assets for a controlled local demonstration."""
from datetime import datetime, timedelta, timezone
from db import SessionLocal, check_schema_current
from models import ParkingLot, SystemSetting, Vehicle

def seed_demo_assets():
    check_schema_current()
    now = datetime.now(timezone(timedelta(hours=8))).replace(tzinfo=None)
    with SessionLocal.begin() as db:
        db.query(SystemSetting).filter_by(settingKey="business_write_lock").with_for_update().one()
        if db.query(SystemSetting).filter_by(settingKey="demo_assets_seeded_v2").first():
            return False
        if db.query(ParkingLot).count() or db.query(Vehicle).count():
            raise ValueError("车辆或停车点已有数据；演示初始化不会混入或覆盖现有业务记录")
        for name, location, total, lat, lon in (
            ("教学区停车点", "教学楼A栋门口", 30, 30.2156, 103.8714),
            ("宿舍区停车点", "学生宿舍1栋楼下", 50, 30.2134, 103.8742),
            ("实验楼停车点", "实验楼旁", 20, 30.2178, 103.8695),
        ):
            db.add(ParkingLot(name=name, location=location, totalSpaces=total, occupiedSpaces=0, latitude=lat, longitude=lon, description="演示数据", createTime=now, updateTime=now))
        db.flush()
        first = db.query(ParkingLot).order_by(ParkingLot.id).first()
        for number, battery in (("EV001", 100), ("EV002", 85)):
            db.add(Vehicle(vehicleNumber=number, parkingLotId=first.id, status="IN_USE", batteryLevel=battery, totalMileage=0, deploymentTime=now, createTime=now, updateTime=now))
        db.add(SystemSetting(settingKey="demo_assets_seeded_v2", settingValue="true"))
    return True

if __name__ == "__main__":
    try:
        created = seed_demo_assets()
    except (ValueError, RuntimeError) as exc:
        raise SystemExit(str(exc)) from None
    except Exception:
        raise SystemExit("演示数据初始化失败，请检查本机数据库与迁移配置") from None
    print("演示资产已创建，无默认密码账号" if created else "演示资产已经初始化，不重复创建")
