import { pickFields, resetForm, getErrorMessage, requiredText, optionalText, idValue, nonnegativeNumber, coordinates } from '../../shared/forms/fields.js'
import { toDateOnly, toShanghaiDateTime } from '../../shared/forms/datetime.js'

export function resolveVehicleId(row, vehicles) {
  const vehicle = vehicles.find(item => String(item.id) === String(row.vehicleId)) ||
    vehicles.find(item => item.vehicleNumber === row.vehicleNumber)
  return vehicle?.id || null
}

export function selectedVehicleId(form, vehicles) {
  const id = idValue(form.vehicleId, '车辆')
  if (!vehicles.some(vehicle => Number(vehicle.id) === id)) throw new Error('所选车辆不存在，请刷新后重新选择')
  return id
}

export function vehiclePayload(form) {
  const batteryLevel = nonnegativeNumber(form.batteryLevel ?? 100, '电量', true)
  if (batteryLevel > 100) throw new Error('电量不能超过 100%')
  return {
    vehicleNumber: requiredText(form.vehicleNumber, '车辆编号'),
    parkingLotId: idValue(form.parkingLotId, '停车点', true),
    deploymentTime: toShanghaiDateTime(form.deploymentTime), batteryLevel, ...coordinates(form)
  }
}

export function parkingPayload(form) {
  const totalSpaces = nonnegativeNumber(form.totalSpaces, '总车位', true)
  if (totalSpaces < 1) throw new Error('总车位至少为 1')
  return {
    name: requiredText(form.name, '停车点名称'), location: optionalText(form.location),
    totalSpaces, description: optionalText(form.description), ...coordinates(form)
  }
}
