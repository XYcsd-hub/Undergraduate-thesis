import { pickFields, resetForm, getErrorMessage, requiredText, optionalText, idValue, nonnegativeNumber, coordinates } from '../../shared/forms/fields.js'
import { toDateOnly, toShanghaiDateTime } from '../../shared/forms/datetime.js'
import { selectedVehicleId } from '../fleet/forms.js'

export function stationPayload(form) {
  const payload = {
    stationName: requiredText(form.stationName, '电站名称'), address: optionalText(form.address),
    totalSlots: nonnegativeNumber(form.totalSlots, '总槽位', true)
  }
  if (payload.totalSlots < 1) throw new Error('总槽位至少为 1')
  return { ...payload, ...coordinates(form) }
}
