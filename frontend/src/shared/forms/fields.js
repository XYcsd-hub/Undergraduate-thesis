export function pickFields(source, fields) {
  return Object.fromEntries(fields.filter(key => source[key] !== undefined).map(key => [key, source[key]]))
}

export function resetForm(target, defaults, initial = {}) {
  for (const key of Object.keys(target)) delete target[key]
  Object.assign(target, defaults, pickFields(initial, Object.keys(defaults)))
  return target
}

export function getErrorMessage(error, fallback = '操作失败') {
  const body = error?.response?.data
  return body?.message || (typeof body?.detail === 'string' ? body.detail : '') || error?.message || fallback
}

export function requiredText(value, label) {
  const text = typeof value === 'string' ? value.trim() : ''
  if (!text) throw new Error(`请填写${label}`)
  return text
}

export function optionalText(value) {
  return typeof value === 'string' ? value.trim() : ''
}

export function idValue(value, label, optional = false) {
  if ((value === '' || value === null || value === undefined) && optional) return null
  const id = Number(value)
  if (!Number.isSafeInteger(id) || id < 1) throw new Error(`请选择${label}`)
  return id
}

export function nonnegativeNumber(value, label, integer = false) {
  const number = Number(value)
  if (value === null || value === '' || !Number.isFinite(number) || number < 0 || (integer && !Number.isInteger(number))) {
    throw new Error(`${label}必须为非负${integer ? '整数' : '数值'}`)
  }
  return number
}

export function coordinates(form) {
  const latEmpty = form.latitude === null || form.latitude === '' || form.latitude === undefined
  const lngEmpty = form.longitude === null || form.longitude === '' || form.longitude === undefined
  if (latEmpty !== lngEmpty) throw new Error('请同时填写经度和纬度，或同时留空')
  if (latEmpty) return { latitude: null, longitude: null }
  const latitude = Number(form.latitude), longitude = Number(form.longitude)
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) throw new Error('经纬度超出有效范围')
  return { latitude, longitude }
}
