export function getPosition(resource) {
  const rawLat = resource?.latitude
  const rawLng = resource?.longitude
  const missing = value => value == null || typeof value === 'boolean' || typeof value === 'object' || (typeof value === 'string' && !value.trim())
  if (missing(rawLat) || missing(rawLng)) return null
  const lat = Number(rawLat)
  const lng = Number(rawLng)
  if (!Number.isFinite(lat) || !Number.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180 || (lat === 0 && lng === 0)) return null
  return { lat, lng }
}
