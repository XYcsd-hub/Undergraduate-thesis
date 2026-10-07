"""geofences HTTP adapter."""
from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session
from core.database import get_db
from core.serialization import serialize
from core.transactions import get_row
from modules.accounts.dependencies import current_user, admin_user
from web.crud import register_collection, register_filter
from web.responses import wrap
from modules.accounts.models import Account
from modules.geofences.models import Geofence
from modules.incidents.models import Violation
from modules.geofences.geometry import contains_point

router = APIRouter()

register_collection(router, 'geofences', Geofence)
register_filter(router, 'geofences', Geofence, 'type', 'type')

@router.get("/api/geofences/search")
def geofence_search(name: str = Query(..., min_length=1, max_length=255), db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    return wrap([serialize(g) for g in db.query(Geofence).filter(Geofence.name.contains(name))])

@router.get("/api/geofences/check-point")
def check_point(latitude: float = Query(..., ge=-90, le=90), longitude: float = Query(..., ge=-180, le=180),
                db: Session = Depends(get_db), user: Account = Depends(current_user)):
    return wrap([serialize(g) for g in db.query(Geofence) if contains_point(g, latitude, longitude)])

@router.get("/api/geofences/parking-violation")
def parking_violation(latitude: float = Query(..., ge=-90, le=90), longitude: float = Query(..., ge=-180, le=180),
                      db: Session = Depends(get_db), user: Account = Depends(current_user)):
    bad = any(contains_point(g, latitude, longitude) for g in db.query(Geofence).filter_by(type="PARKING_FORBIDDEN"))
    return wrap("PARKING_FORBIDDEN" if bad else "NONE", "检测到违规停车" if bad else "未检测到违规停车")

@router.get("/api/geofences/{id:int}/statistics")
def geofence_stats(id: int, db: Session = Depends(get_db), user: Account = Depends(admin_user)):
    fence = get_row(db, Geofence, id, "围栏不存在")
    return wrap({"geofenceName": fence.name, "geofenceType": fence.type,
                 "totalViolations": sum(contains_point(fence, v.latitude, v.longitude) for v in db.query(Violation))})
