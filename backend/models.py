from sqlalchemy import BigInteger, Boolean, Date, DateTime, Double, Index, Integer, String, Text, UniqueConstraint
from sqlalchemy.orm import mapped_column
from db import Base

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

def model(name, table, fields, unique=()):
    constraints = [UniqueConstraint(*cols, name="uq_batteries_current_vehicle" if table == "batteries" and cols == ("currentVehicleId",) else None) for cols in unique]
    indexes = [Index(f"ix_{table}_{field}", field) for field in INDEX_FIELDS.get(table, ())]
    attrs = {"__tablename__": table, "__table_args__": tuple(constraints + indexes) + ({"mysql_charset":"utf8mb4", "mysql_collate":"utf8mb4_0900_as_cs"},)}
    types = {"str": String(255), "text": Text(), "int": Integer(), "long": BigInteger().with_variant(Integer(), "sqlite"), "float": Double(),
             "bool": Boolean(), "datetime": DateTime(), "date": Date()}
    for field, typ in fields.items():
        if field == "id":
            attrs[field] = mapped_column(types["long"], primary_key=True, autoincrement=True)
        else:
            required = (name,field) in {("Vehicle","vehicleNumber"),("WorkOrder","orderNumber"),("Battery","batteryNumber"),("Account","username"),("Account","passwordHash"),("Account","name"),("Account","role"),("ParkingLot","name"),("Personnel","name"),("Geofence","name"),("BatteryStation","stationName"),("Accident","accidentNumber"),("Violation","violationNumber"),("StatusLog","entityType"),("StatusLog","entityId")}
            attrs[field] = mapped_column(types[typ], nullable=not required)
    return type(name, (Base,), attrs)

Vehicle = model("Vehicle", "vehicles", {"id":"long","vehicleNumber":"str","parkingLotId":"long","deploymentTime":"datetime","status":"str","latitude":"float","longitude":"float","batteryLevel":"int","totalMileage":"int","lastMaintenanceDate":"datetime","nextMaintenanceDate":"datetime","lastInspectionDate":"datetime","nextInspectionDate":"datetime","createTime":"datetime","updateTime":"datetime"}, (("vehicleNumber",),))
WorkOrder = model("WorkOrder", "work_orders", {"id":"long","orderNumber":"str","type":"str","status":"str","vehicleId":"long","vehicleNumber":"str","personnelId":"long","personnelName":"str","sourceArea":"str","targetArea":"str","sourceParkingLotId":"long","targetParkingLotId":"long","description":"text","priority":"str","assignedTime":"datetime","acceptedTime":"datetime","executionStartTime":"datetime","executionEndTime":"datetime","completedTime":"datetime","exceptionReason":"text","evaluation":"text","rating":"int","createTime":"datetime","updateTime":"datetime"}, (("orderNumber",),))
Battery = model("Battery", "batteries", {"id":"long","batteryNumber":"str","batteryModel":"str","totalChargeCycles":"int","usedChargeCycles":"int","healthStatus":"str","healthPercentage":"float","currentVehicleId":"long","currentVehicleNumber":"str","stationId":"long","stationName":"str","lastSwapTime":"datetime","nextEstimatedSwapTime":"datetime","createTime":"datetime","updateTime":"datetime"}, (("batteryNumber",), ("currentVehicleId",)))
BatteryStation = model("BatteryStation", "battery_stations", {"id":"long","stationName":"str","stationCode":"str","latitude":"float","longitude":"float","address":"str","totalSlots":"int","availableSlots":"int","chargingSlots":"int","totalBatteries":"int","availableBatteries":"int","status":"str","createTime":"datetime","updateTime":"datetime"})
Personnel = model("Personnel", "operation_personnel", {"id":"long","name":"str","phone":"str","employeeNumber":"str","operationArea":"str","status":"str","shiftSchedule":"str","joinDate":"date","createTime":"datetime","updateTime":"datetime"})
Geofence = model("Geofence", "geofences", {"id":"long","name":"str","type":"str","coordinates":"text","centerLatitude":"float","centerLongitude":"float","radius":"float","color":"str","description":"text","vehicleCount":"int","violationCount":"int","createTime":"datetime","updateTime":"datetime"})
Violation = model("Violation", "violations", {"id":"long","violationNumber":"str","vehicleId":"long","vehicleNumber":"str","reporterAccountId":"long","type":"str","latitude":"float","longitude":"float","location":"str","violationTime":"datetime","status":"str","workOrderId":"long","workOrderNumber":"str","evidence":"text","description":"text","handlingResult":"text","createTime":"datetime","updateTime":"datetime"}, (("violationNumber",),))
Accident = model("Accident", "accidents", {"id":"long","accidentNumber":"str","vehicleId":"long","vehicleNumber":"str","reporterAccountId":"long","type":"str","latitude":"float","longitude":"float","location":"str","accidentTime":"datetime","status":"str","description":"text","causeAnalysis":"text","responsibility":"str","liabilityPercentage":"str","damageAssessment":"text","estimatedCost":"float","actualCost":"float","insuranceClaimNumber":"str","insuranceProcessed":"bool","workOrderId":"long","handlingResult":"text","createTime":"datetime","updateTime":"datetime"}, (("accidentNumber",),))
Maintenance = model("Maintenance", "maintenance_records", {"id":"long","vehicleId":"long","vehicleNumber":"str","type":"str","description":"text","cost":"float","operator":"str","workshop":"str","maintenanceDate":"datetime","nextMaintenanceDate":"datetime","createTime":"datetime","updateTime":"datetime"})
ParkingLot = model("ParkingLot", "parking_lots", {"id":"long","name":"str","location":"str","totalSpaces":"int","occupiedSpaces":"int","description":"text","latitude":"float","longitude":"float","createTime":"datetime","updateTime":"datetime"})
StatusLog = model("StatusLog", "status_change_logs", {"id":"long","entityType":"str","entityId":"long","vehicleNumber":"str","oldStatus":"str","newStatus":"str","changeReason":"text","operator":"str","changeTime":"datetime","createTime":"datetime"})
Account = model("Account", "accounts", {"id":"long","username":"str","passwordHash":"str","name":"str","role":"str","createTime":"datetime"}, (("username",),))
AuthSession = model("AuthSession", "auth_sessions", {"id":"long","accountId":"long","tokenHash":"str","createTime":"datetime","expiresAt":"datetime","revoked":"bool"})
SystemSetting = model("SystemSetting", "app_settings", {"id":"long","settingKey":"str","settingValue":"str"}, (("settingKey",),))

MODELS = {"vehicles":Vehicle,"work-orders":WorkOrder,"batteries":Battery,"stations":BatteryStation,"personnel":Personnel,"geofences":Geofence,"violations":Violation,"accidents":Accident,"maintenance":Maintenance,"parking-lots":ParkingLot}
DEFAULTS = {
 "Vehicle":{"status":"IN_USE","batteryLevel":100,"totalMileage":0},
 "WorkOrder":{"status":"PENDING","priority":"NORMAL"},
 "Battery":{"usedChargeCycles":0,"healthStatus":"GOOD","healthPercentage":100.0},
 "BatteryStation":{"status":"NORMAL","availableSlots":"totalSlots","availableBatteries":"totalBatteries","chargingSlots":0},
 "Personnel":{"status":"AVAILABLE"}, "Geofence":{"vehicleCount":0,"violationCount":0},
 "Violation":{"status":"DETECTED"}, "Accident":{"status":"REPORTED","insuranceProcessed":False},
 "ParkingLot":{"totalSpaces":20,"occupiedSpaces":0}}
