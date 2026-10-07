const shanghaiFormatter = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23'
})

export function pickFields(source, fields) {
  return Object.fromEntries(fields.filter(key => source[key] !== undefined).map(key => [key, source[key]]))
}

// Delete old keys as well as overwriting values: reactive forms can otherwise retain
// generated record numbers, old asset IDs and workflow fields after editing.
export function resetForm(target, defaults, initial = {}) {
  for (const key of Object.keys(target)) delete target[key]
  Object.assign(target, defaults, pickFields(initial, Object.keys(defaults)))
  return target
}

export function getErrorMessage(error, fallback = '操作失败') {
  const body = error?.response?.data
  return body?.message || (typeof body?.detail === 'string' ? body.detail : '') || error?.message || fallback
}

function validateDate(text) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(text)
  if (!match) throw new Error('日期格式应为 YYYY-MM-DD')
  const [, year, month, day] = match.map(Number)
  const date = new Date(Date.UTC(year, month - 1, day))
  if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) {
    throw new Error('日期无效')
  }
  return text
}

function shanghaiParts(value) {
  const date = value instanceof Date ? value : new Date(value)
  if (!Number.isFinite(date.getTime())) throw new Error('日期或时间无效')
  return Object.fromEntries(shanghaiFormatter.formatToParts(date).map(part => [part.type, part.value]))
}

export function toDateOnly(value) {
  if (value === null || value === undefined || value === '') return null
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) return validateDate(value)
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?$/.test(value)) return validateDate(value.slice(0, 10))
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}/.test(value)) validateDate(value.slice(0, 10))
  const parts = shanghaiParts(value)
  return `${parts.year}-${parts.month}-${parts.day}`
}

// The database and API use campus time explicitly. A timezone-less picker value
// describes a Shanghai wall clock; a Date or offset ISO value describes an instant.
export function toShanghaiDateTime(value) {
  if (value === null || value === undefined || value === '') return null
  if (typeof value === 'string') {
    if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return `${validateDate(value)}T00:00:00+08:00`
    const local = /^(\d{4}-\d{2}-\d{2})[T ](\d{2}):(\d{2})(?::(\d{2})(?:\.\d+)?)?$/.exec(value)
    if (local) {
      validateDate(local[1])
      if (Number(local[2]) > 23 || Number(local[3]) > 59 || Number(local[4] || 0) > 59) throw new Error('时间无效')
      return `${local[1]}T${local[2]}:${local[3]}:${local[4] || '00'}+08:00`
    }
    if (/^\d{4}-\d{2}-\d{2}/.test(value)) validateDate(value.slice(0, 10))
  }
  const parts = shanghaiParts(value)
  return `${parts.year}-${parts.month}-${parts.day}T${parts.hour}:${parts.minute}:${parts.second}+08:00`
}

function requiredText(value, label) {
  const text = typeof value === 'string' ? value.trim() : ''
  if (!text) throw new Error(`请填写${label}`)
  return text
}

function optionalText(value) {
  return typeof value === 'string' ? value.trim() : ''
}

function idValue(value, label, optional = false) {
  if ((value === '' || value === null || value === undefined) && optional) return null
  const id = Number(value)
  if (!Number.isSafeInteger(id) || id < 1) throw new Error(`请选择${label}`)
  return id
}

function nonnegativeNumber(value, label, integer = false) {
  const number = Number(value)
  if (value === null || value === '' || !Number.isFinite(number) || number < 0 || (integer && !Number.isInteger(number))) {
    throw new Error(`${label}必须为非负${integer ? '整数' : '数值'}`)
  }
  return number
}

export function resolveVehicleId(row, vehicles) {
  const vehicle = vehicles.find(item => String(item.id) === String(row.vehicleId)) ||
    vehicles.find(item => item.vehicleNumber === row.vehicleNumber)
  return vehicle?.id || null
}

function selectedVehicleId(form, vehicles) {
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

function eventFacts(form, vehicles, timeField) {
  const facts = {
    vehicleId: selectedVehicleId(form, vehicles), type: requiredText(form.type, '事件类型'),
    location: requiredText(form.location, '位置'), description: requiredText(form.description, '事件描述')
  }
  const time = toShanghaiDateTime(form[timeField])
  if (time) facts[timeField] = time
  return facts
}

export function violationPayload(form, vehicles) {
  return eventFacts(form, vehicles, 'violationTime')
}

export function accidentPayload(form, vehicles, admin = false) {
  const facts = eventFacts(form, vehicles, 'accidentTime')
  if (!admin) return facts
  return {
    ...facts, status: requiredText(form.status, '事故状态'),
    causeAnalysis: optionalText(form.causeAnalysis), responsibility: optionalText(form.responsibility),
    estimatedCost: nonnegativeNumber(form.estimatedCost, '预估费用'), handlingResult: optionalText(form.handlingResult)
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

export function stationPayload(form) {
  const payload = {
    stationName: requiredText(form.stationName, '电站名称'), address: optionalText(form.address),
    totalSlots: nonnegativeNumber(form.totalSlots, '总槽位', true)
  }
  if (payload.totalSlots < 1) throw new Error('总槽位至少为 1')
  return { ...payload, ...coordinates(form) }
}

export function parkingPayload(form) {
  const totalSpaces = nonnegativeNumber(form.totalSpaces, '总车位', true)
  if (totalSpaces < 1) throw new Error('总车位至少为 1')
  return {
    name: requiredText(form.name, '停车点名称'), location: optionalText(form.location),
    totalSpaces, description: optionalText(form.description), ...coordinates(form)
  }
}

function coordinates(form) {
  const latEmpty = form.latitude === null || form.latitude === '' || form.latitude === undefined
  const lngEmpty = form.longitude === null || form.longitude === '' || form.longitude === undefined
  if (latEmpty !== lngEmpty) throw new Error('请同时填写经度和纬度，或同时留空')
  if (latEmpty) return { latitude: null, longitude: null }
  const latitude = Number(form.latitude), longitude = Number(form.longitude)
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) throw new Error('经纬度超出有效范围')
  return { latitude, longitude }
}
