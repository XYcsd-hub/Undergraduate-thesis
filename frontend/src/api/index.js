import { authApi, accountsApi } from '../features/accounts/api.js'
import { vehiclesApi, parkingLotsApi } from '../features/fleet/api.js'
import { workOrdersApi, personnelApi } from '../features/operations/api.js'
import { batteriesApi, stationsApi } from '../features/energy/api.js'
import { geofencesApi } from '../features/geofences/api.js'
import { violationsApi, accidentsApi } from '../features/incidents/api.js'
import { maintenanceApi } from '../features/maintenance/api.js'
import { dashboardApi } from '../features/dashboard/api.js'

// Compatibility facade; pages import only their own feature APIs.
export default {
  auth: authApi,
  accounts: accountsApi,
  vehicles: vehiclesApi,
  parkingLots: parkingLotsApi,
  workOrders: workOrdersApi,
  personnel: personnelApi,
  batteries: batteriesApi,
  stations: stationsApi,
  geofences: geofencesApi,
  violations: violationsApi,
  accidents: accidentsApi,
  maintenance: maintenanceApi,
  dashboard: dashboardApi
}
