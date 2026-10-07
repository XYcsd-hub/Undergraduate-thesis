import { pickFields, resetForm, getErrorMessage, requiredText, optionalText, idValue, nonnegativeNumber, coordinates } from '../../shared/forms/fields.js'
import { toDateOnly, toShanghaiDateTime } from '../../shared/forms/datetime.js'
import { selectedVehicleId } from '../fleet/forms.js'

export function workOrderPayload(form, vehicles) {
  const type = requiredText(form.type, '工单类型')
  const sourceParkingLotId = idValue(form.sourceParkingLotId, '原停车点', true)
  const targetParkingLotId = idValue(form.targetParkingLotId, '目标停车点', type !== 'DISPATCH')
  if (type === 'DISPATCH' && sourceParkingLotId === targetParkingLotId) throw new Error('原停车点与目标停车点不能相同')
  return {
    type, vehicleId: selectedVehicleId(form, vehicles), sourceParkingLotId, targetParkingLotId,
    priority: form.priority === 'HIGH' ? 'HIGH' : 'NORMAL', description: optionalText(form.description)
  }
}

export function personnelPayload(form, creating = false) {
  const payload = {
    name: requiredText(form.name, '姓名'), phone: optionalText(form.phone),
    shiftSchedule: optionalText(form.shiftSchedule), joinDate: toDateOnly(form.joinDate)
  }
  if (creating && optionalText(form.employeeNumber)) payload.employeeNumber = form.employeeNumber.trim()
  return payload
}
