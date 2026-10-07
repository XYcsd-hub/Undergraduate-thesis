from core.orm import model

Geofence = model('Geofence', 'geofences', {'id': 'long', 'name': 'str', 'type': 'str', 'coordinates': 'text', 'centerLatitude': 'float', 'centerLongitude': 'float', 'radius': 'float', 'color': 'str', 'description': 'text', 'vehicleCount': 'int', 'violationCount': 'int', 'createTime': 'datetime', 'updateTime': 'datetime'}, required=('name',), indexes=(), module=__name__)
