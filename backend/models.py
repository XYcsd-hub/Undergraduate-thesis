"""Legacy model import facade. Definitions live with their owning business module."""
from core.models import SystemSetting
from modules.fleet.models import Vehicle, ParkingLot, StatusLog
from modules.operations.models import WorkOrder, Personnel
from modules.energy.models import Battery, BatteryStation
from modules.incidents.models import Violation, Accident
from modules.maintenance.models import Maintenance
from modules.geofences.models import Geofence
from modules.accounts.models import Account, AuthSession

MODELS = {"vehicles":Vehicle,"work-orders":WorkOrder,"batteries":Battery,"stations":BatteryStation,"personnel":Personnel,"geofences":Geofence,"violations":Violation,"accidents":Accident,"maintenance":Maintenance,"parking-lots":ParkingLot}

DEFAULTS = {
 "Vehicle":{"status":"IN_USE","batteryLevel":100,"totalMileage":0},
 "WorkOrder":{"status":"PENDING","priority":"NORMAL"},
 "Battery":{"usedChargeCycles":0,"healthStatus":"GOOD","healthPercentage":100.0},
 "BatteryStation":{"status":"NORMAL","availableSlots":"totalSlots","availableBatteries":"totalBatteries","chargingSlots":0},
 "Personnel":{"status":"AVAILABLE"}, "Geofence":{"vehicleCount":0,"violationCount":0},
 "Violation":{"status":"DETECTED"}, "Accident":{"status":"REPORTED","insuranceProcessed":False},
 "ParkingLot":{"totalSpaces":20,"occupiedSpaces":0}}
