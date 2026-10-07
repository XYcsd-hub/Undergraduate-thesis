// Compatibility facade: shared primitives and feature-owned payload contracts.
export { pickFields, resetForm, getErrorMessage } from '../shared/forms/fields.js'
export { toDateOnly, toShanghaiDateTime } from '../shared/forms/datetime.js'
export { resolveVehicleId, vehiclePayload, parkingPayload } from '../features/fleet/forms.js'
export { workOrderPayload, personnelPayload } from '../features/operations/forms.js'
export { stationPayload } from '../features/energy/forms.js'
export { maintenancePayload } from '../features/maintenance/forms.js'
export { violationPayload, accidentPayload } from '../features/incidents/forms.js'
