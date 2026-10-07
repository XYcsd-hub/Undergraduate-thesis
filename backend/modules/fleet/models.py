from core.orm import model

Vehicle = model('Vehicle', 'vehicles', {'id': 'long', 'vehicleNumber': 'str', 'parkingLotId': 'long', 'deploymentTime': 'datetime', 'status': 'str', 'latitude': 'float', 'longitude': 'float', 'batteryLevel': 'int', 'totalMileage': 'int', 'lastMaintenanceDate': 'datetime', 'nextMaintenanceDate': 'datetime', 'lastInspectionDate': 'datetime', 'nextInspectionDate': 'datetime', 'createTime': 'datetime', 'updateTime': 'datetime'}, (('vehicleNumber',),), required=('vehicleNumber',), indexes=('parkingLotId', 'status'), module=__name__)

ParkingLot = model('ParkingLot', 'parking_lots', {'id': 'long', 'name': 'str', 'location': 'str', 'totalSpaces': 'int', 'occupiedSpaces': 'int', 'description': 'text', 'latitude': 'float', 'longitude': 'float', 'createTime': 'datetime', 'updateTime': 'datetime'}, required=('name',), indexes=(), module=__name__)

StatusLog = model('StatusLog', 'status_change_logs', {'id': 'long', 'entityType': 'str', 'entityId': 'long', 'vehicleNumber': 'str', 'oldStatus': 'str', 'newStatus': 'str', 'changeReason': 'text', 'operator': 'str', 'changeTime': 'datetime', 'createTime': 'datetime'}, required=('entityType', 'entityId'), indexes=('entityId', 'vehicleNumber', 'changeTime'), module=__name__)
