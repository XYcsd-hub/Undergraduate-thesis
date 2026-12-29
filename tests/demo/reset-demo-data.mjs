#!/usr/bin/env node
/**
 * Reset business data and seed a small campus demo dataset (Q-18 / T-055).
 *
 * Usage:
 *   BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=... ADMIN_PASSWORD=... \
 *   DEMO_USER_PASSWORD=... node tests/demo/reset-demo-data.mjs
 *
 * Requires an ADMIN account. System users/roles are preserved; all business tables are cleared.
 * Demo users are created only when DEMO_USER_PASSWORD is provided (no hardcoded passwords).
 */
const BASE_URL = process.env.BASE_URL || 'http://localhost:8080/api/v1'
const ADMIN_USERNAME = process.env.ADMIN_USERNAME
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD
const DEMO_USER_PASSWORD = process.env.DEMO_USER_PASSWORD || ''

if (!ADMIN_USERNAME || !ADMIN_PASSWORD) {
  console.error('ADMIN_USERNAME and ADMIN_PASSWORD are required')
  process.exit(1)
}

const CENTER = { lng: 103.8706, lat: 30.2178 }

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
    throw new Error(`${method} ${path}: non-JSON response ${response.status}`)
  }
  if (response.status !== 200 || payload?.code !== 0) {
    throw new Error(`${method} ${path}: ${response.status} ${text.slice(0, 300)}`)
  }
  return payload.data
}

function rectangle(lng, lat, dLng, dLat) {
  return [
    { lng, lat },
    { lng: lng + dLng, lat },
    { lng: lng + dLng, lat: lat + dLat },
    { lng, lat: lat + dLat },
  ]
}

async function main() {
  const login = await api('POST', '/auth/login', null, {
    username: ADMIN_USERNAME,
    password: ADMIN_PASSWORD,
  })
  const token = login.token
  await api('POST', '/admin/demo-data/reset', token, {})
  console.log('Business data cleared.')

  const layout = [
    { name: '演示-东区站', type: 'STATION', lng: CENTER.lng - 0.0042, lat: CENTER.lat - 0.002, capacity: 30 },
    { name: '演示-西区站', type: 'STATION', lng: CENTER.lng + 0.001, lat: CENTER.lat - 0.002, capacity: 30 },
    { name: '演示-图书馆停车区', type: 'PARKING', lng: CENTER.lng - 0.002, lat: CENTER.lat + 0.001, capacity: 40 },
    { name: '演示-充电区', type: 'CHARGING', lng: CENTER.lng + 0.0005, lat: CENTER.lat + 0.001, capacity: 20 },
    { name: '演示-教学楼禁停区', type: 'NO_PARKING', lng: CENTER.lng - 0.0005, lat: CENTER.lat + 0.003, capacity: null },
  ]
  const areas = []
  for (const item of layout) {
    const area = await api('POST', '/areas', token, {
      name: item.name,
      areaType: item.type,
      boundary: rectangle(item.lng, item.lat, 0.0015, 0.0015),
      capacity: item.capacity,
    })
    areas.push({ ...item, id: area.id })
  }
  const stations = areas.filter((a) => a.type === 'STATION')

  let batteryCount = 0
  const vehicleCounts = stations.map(() => 4)
  for (let i = 0; i < 12; i++) {
    await api('POST', '/batteries', token, {
      batteryNo: `DEMO-BAT-${String(i + 1).padStart(3, '0')}`,
      status: i < 8 ? 'IN_USE' : 'IDLE',
      batteryLevel: 60 + (i % 4) * 10,
    })
    batteryCount++
  }
  const batteries = await api('GET', '/batteries?page=1&size=50&keyword=DEMO-BAT', token)
  let vehicleNo = 0
  for (let s = 0; s < stations.length; s++) {
    for (let i = 0; i < vehicleCounts[s]; i++) {
      vehicleNo++
      const station = stations[s]
      const vehicle = await api('POST', '/vehicles', token, {
        vehicleNo: `DEMO-EB-${String(vehicleNo).padStart(3, '0')}`,
        currentBatteryId: batteries.list[vehicleNo - 1]?.id ?? null,
        currentAreaId: station.id,
      })
      await api('POST', `/vehicles/${vehicle.id}/status`, token, {
        longitude: station.lng + 0.0007,
        latitude: station.lat + 0.0007,
        batteryLevel: 55 + (vehicleNo % 5) * 8,
        faultFlag: 0,
        reportedAt: new Date().toISOString().slice(0, 23),
        dataSource: 'MANUAL',
      })
    }
  }

  if (DEMO_USER_PASSWORD) {
    const roles = await api('GET', '/roles?page=1&size=50', token)
    const roleByCode = new Map((roles.list || []).map((role) => [role.code, role.id]))
    const demoUsers = [
      { username: 'demo_student', displayName: '演示学生', role: 'USER' },
      { username: 'demo_maintenance', displayName: '演示运维', role: 'MAINTENANCE' },
      { username: 'demo_operator', displayName: '演示运营', role: 'OPERATOR' },
    ]
    for (const user of demoUsers) {
      const existing = await api(
        'GET',
        `/users?page=1&size=10&keyword=${encodeURIComponent(user.username)}`,
        token,
      ).catch(() => ({ list: [] }))
      if ((existing.list || []).some((u) => u.username === user.username)) {
        continue
      }
      const roleId = roleByCode.get(user.role)
      await api('POST', '/users', token, {
        username: user.username,
        displayName: user.displayName,
        password: DEMO_USER_PASSWORD,
        roleIds: roleId ? [roleId] : [],
      })
    }
  } else {
    console.log('DEMO_USER_PASSWORD not set; skipped demo user creation.')
  }

  console.log(
    `Demo data ready: ${areas.length} areas, ${batteryCount} batteries, ${vehicleNo} vehicles.`,
  )
}

main().catch((error) => {
  console.error(error.message)
  process.exit(1)
})
