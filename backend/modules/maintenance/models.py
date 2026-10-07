from core.orm import model

Maintenance = model('Maintenance', 'maintenance_records', {'id': 'long', 'vehicleId': 'long', 'vehicleNumber': 'str', 'type': 'str', 'description': 'text', 'cost': 'float', 'operator': 'str', 'workshop': 'str', 'maintenanceDate': 'datetime', 'nextMaintenanceDate': 'datetime', 'createTime': 'datetime', 'updateTime': 'datetime'}, required=(), indexes=('vehicleId', 'maintenanceDate'), module=__name__)
