#!/usr/bin/env node
/**
 * Stage 8 local performance dataset seeder.
 * Run only against an isolated test database with a bootstrap admin.
 */
const BASE_URL = process.env.BASE_URL || 'http://localhost:8080/api/v1'
const ADMIN_USERNAME = process.env.ADMIN_USERNAME
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD

if (!ADMIN_USERNAME || !ADMIN_PASSWORD) {
  console.error('ADMIN_USERNAME and ADMIN_PASSWORD are required')
  process.exit(1)
}

const runId = (process.env.RUN_ID || Date.now().toString(36)).slice(-8)
const offset = (Number.parseInt(runId, 36) % 700) + 1
const baseLng = 99.0 + offset * 0.001
const baseLat = 26.0 + offset * 0.001

async function api(method, path, token, body) {
  const headers = {}
  if (token) headers.Authorization = `Bearer ${token}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  const response = await fetch(`${BASE_URL}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await response.text()
  let payload
  try {
    payload = text ? JSON.parse(text) : null
  } catch {
    throw new Error(`${method} ${path}: non-JSON response ${response.status} ${text.slice(0, 200)}`)
  }
  if (response.status !== 200 || payload?.code !== 0) {
    throw new Error(`${method} ${path}: ${response.status} ${text.slice(0, 300)}`)
  }
  return payload.data
}

function localNow() {
  return new Date().toISOString().slice(0, 19)
}

function stationBoundary(lng, lat) {
  return [
    { lng, lat },
    { lng: lng + 0.008, lat },
    { lng: lng + 0.008, lat: lat + 0.008 },
    { lng, lat: lat + 0.008 },
  ]
}

async function main() {
  const login = await api('POST', '/auth/login', null, { username: ADMIN_USERNAME, password: ADMIN_PASSWORD })
  const token = login.token
  const adminId = login.user.id
  const stations = []
  const vehicles = []

  // Five source stations with 20 vehicles each + one empty destination station.
  for (let s = 0; s < 6; s++) {
    const lng = baseLng + s * 0.02
    const lat = baseLat + s * 0.02
    const station = await api('POST', '/areas', token, {
      name: `PERF站-${runId}-${s}`,
      areaType: 'STATION',
      boundary: stationBoundary(lng, lat),
      capacity: 40,
    })
    stations.push({ id: station.id, lng, lat, centerLng: lng + 0.004, centerLat: lat + 0.004 })
    if (s === 5) continue
    for (let i = 0; i < 20; i++) {
      const vehicle = await api('POST', '/vehicles', token, {
        vehicleNo: `PERF-${runId}-${s}-${i}`,
        currentAreaId: station.id,
      })
      await api('POST', `/vehicles/${vehicle.id}/status`, token, {
        longitude: lng + 0.004,
        latitude: lat + 0.004,
        batteryLevel: 60 + ((i * 7) % 35),
        faultFlag: 0,
        reportedAt: localNow(),
        dataSource: 'MANUAL',
      })
      vehicles.push({ id: vehicle.id, stationIndex: s })
    }
  }

  // Completed rentals provide vehicle-usage and rental-history data for dashboard queries.
  for (let i = 0; i < 30; i++) {
    const vehicle = vehicles[i]
    const station = stations[vehicle.stationIndex]
    const rental = await api('POST', '/rentals', token, { vehicleId: vehicle.id })
    await api('POST', `/rentals/${rental.id}/finish`, token, {
      longitude: station.centerLng,
      latitude: station.centerLat,
    })
  }

  // Fault reports auto-create work orders and mark vehicles faulty.
  for (let i = 0; i < 12; i++) {
    const vehicle = vehicles[40 + i]
    const station = stations[vehicle.stationIndex]
    await api('POST', '/fault-reports', token, {
      vehicleId: vehicle.id,
      faultType: 'BRAKE',
      description: `性能测试故障-${i}`,
      longitude: station.centerLng,
      latitude: station.centerLat,
    })
  }

  // Mix of manual charging alerts (some handled, some open).
  for (let i = 0; i < 8; i++) {
    const vehicle = vehicles[60 + i]
    const station = stations[vehicle.stationIndex]
    const alert = await api('POST', '/alerts', token, {
      alertType: 'CHARGING_ANOMALY',
      vehicleId: vehicle.id,
      areaId: station.id,
      description: `性能测试充电告警-${i}`,
    })
    if (i < 3) {
      await api('POST', `/alerts/${alert.id}/handle`, token, {
        status: 'HANDLED',
        handleResult: '性能测试已处理',
      })
    }
  }

  // Two dispatch plans (one confirmed, one rejected) for dashboard dispatch statistics.
  const rules = { shortageThreshold: 2, surplusThreshold: 3, minBatteryLevel: 30 }
  const areaIds = stations.map((item) => item.id)
  const firstPlan = await api('POST', '/dispatch/plans/generate', token, { areaIds, ruleOverrides: rules })
  if (firstPlan.plan) {
    await api('POST', `/dispatch/plans/${firstPlan.plan.id}/confirm`, token, {})
  }
  const secondPlan = await api('POST', '/dispatch/plans/generate', token, { areaIds, ruleOverrides: rules })
  if (secondPlan.plan) {
    await api('POST', `/dispatch/plans/${secondPlan.plan.id}/reject`, token, { reason: '性能测试驳回' })
  }

  console.log(
    JSON.stringify(
      {
        runId,
        adminId,
        stations: stations.length,
        vehicles: vehicles.length,
        completedRentals: 30,
        faultReports: 12,
        alerts: 8,
        dispatchPlans: [firstPlan.plan?.id ?? null, secondPlan.plan?.id ?? null],
        sampleVehicleId: vehicles[0].id,
      },
      null,
      2,
    ),
  )
}

main().catch((error) => {
  console.error(error instanceof Error ? error.message : error)
  process.exit(1)
})
