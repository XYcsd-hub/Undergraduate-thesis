import { pickFields, resetForm, getErrorMessage, requiredText, optionalText, idValue, nonnegativeNumber, coordinates } from '../../shared/forms/fields.js'
import { toDateOnly, toShanghaiDateTime } from '../../shared/forms/datetime.js'
import { selectedVehicleId } from '../fleet/forms.js'

export function maintenancePayload(form, vehicles) {
  const maintenanceDate = toDateOnly(form.maintenanceDate)
  const nextMaintenanceDate = toDateOnly(form.nextMaintenanceDate)
  if (!maintenanceDate) throw new Error('请选择维保日期')
  if (nextMaintenanceDate && nextMaintenanceDate < maintenanceDate) throw new Error('下次维保日期不能早于本次维保日期')
  return {
    vehicleId: selectedVehicleId(form, vehicles), type: requiredText(form.type, '维保类型'),
    description: optionalText(form.description), cost: nonnegativeNumber(form.cost, '费用'),
    operator: optionalText(form.operator), workshop: optionalText(form.workshop),
    maintenanceDate, nextMaintenanceDate
  }
}
