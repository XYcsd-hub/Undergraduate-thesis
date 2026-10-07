"""Composition only: adding a module does not alter other module routers."""
from fastapi import APIRouter
from modules.fleet.routes import router as fleet_router
from modules.energy.routes import router as energy_router
from modules.operations.routes import router as operations_router
from modules.geofences.routes import router as geofences_router
from modules.incidents.routes import router as incidents_router
from modules.maintenance.routes import router as maintenance_router
from modules.dashboard.routes import router as dashboard_router

router = APIRouter()
router.include_router(fleet_router)
router.include_router(energy_router)
router.include_router(operations_router)
router.include_router(geofences_router)
router.include_router(incidents_router)
router.include_router(maintenance_router)
router.include_router(dashboard_router)
