#!/usr/bin/env node
/**
 * Stage 7 API integration workflow.
 *
 * Usage:
 *   BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=... ADMIN_PASSWORD=... \
 *   node tests/integration/http-workflow.mjs
 *
 * The backend must be running with a fresh/prepared database and a bootstrap admin.
 * No third-party dependencies are required (Node.js 18+ built-in fetch).
 */
import assert from 'node:assert/strict'

const BASE_URL = process.env.BASE_URL || 'http://localhost:8080/api/v1'
const ADMIN_USERNAME = process.env.ADMIN_USERNAME
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD

if (!ADMIN_USERNAME || !ADMIN_PASSWORD) {
  console.error('ADMIN_USERNAME and ADMIN_PASSWORD are required')
  process.exit(1)
}

const runId = (process.env.RUN_ID || Date.now().toString(36)).slice(-8)
const USER_PASSWORD = process.env.TEST_USER_PASSWORD || `It#${runId}`
const ADMIN_ORIGIN = process.env.FRONTEND_ORIGIN || 'http://localhost:5173'
// Keep each run's geofences in a disjoint coordinate range so the script is repeatable on one database.
const RUN_OFFSET = (Number.parseInt(runId, 36) % 800) + 1
const BASE_LNG = 104.0 + RUN_OFFSET * 0.001
const BASE_LAT = 30.5 + RUN_OFFSET * 0.001
const SOURCE_CENTER = { lng: BASE_LNG + 0.005, lat: BASE_LAT + 0.003 }
const DEST_CENTER = { lng: BASE_LNG + 0.025, lat: BASE_LAT + 0.003 }
const OUTSIDE_POINT = { lng: BASE_LNG + 0.2, lat: BASE_LAT + 0.05 }

function localNow() {
  return new Date().toISOString().slice(0, 19)
}

function localDate() {
  const value = new Date()
  const month = String(value.getMonth() + 1).padStart(2, '0')
  const day = String(value.getDate()).padStart(2, '0')
  return `${value.getFullYear()}-${month}-${day}`
}

async function api(method, path, options = {}) {
  const { token, body, expectStatus = 200, expectCode = 0 } = options
  const headers = {}
  if (token) {
    headers.Authorization = `Bearer ${token}`
  }
  let requestBody
  if (body instanceof FormData) {
    requestBody = body
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    requestBody = JSON.stringify(body)
  }
  const response = await fetch(`${BASE_URL}${path}`, {
    method,
    headers,
    body: requestBody,
  })
  const text = await response.text()
  let payload
  try {
    payload = text ? JSON.parse(text) : null
  } catch {
    throw new Error(`${method} ${path}: non-JSON response (${response.status}) ${text.slice(0, 300)}`)
  }
  if (response.status !== expectStatus) {
    throw new Error(
      `${method} ${path}: expected HTTP ${expectStatus}, got ${response.status}: ${text.slice(0, 400)}`,
    )
  }
  if (!payload || payload.code !== expectCode) {
    throw new Error(`${method} ${path}: expected code ${expectCode}, got ${text.slice(0, 400)}`)
  }
  return payload.data
}

async function login(username, password) {
  return api('POST', '/auth/login', { body: { username, password } })
}

const results = []
async function step(name, fn) {
  try {
    await fn()
    results.push({ name, ok: true })
    console.log(`PASS  ${name}`)
  } catch (error) {
    results.push({ name, ok: false })
    console.error(`FAIL  ${name}`)
    console.error(error instanceof Error ? error.message : error)
    throw error
  }
}

let adminToken
let adminId
let studentToken
let studentId
let sourceArea
let destArea
let sourceVehicles = []
let violationAlertId
let faultWorkOrderId
let fileId

async function main() {
  await step('health endpoint is public', async () => {
    const data = await api('GET', '/health')
    assert.equal(data.status, 'UP')
  })

  await step('CORS preflight allows SPA origin and Authorization header', async () => {
    const response = await fetch(`${BASE_URL}/auth/login`, {
      method: 'OPTIONS',
      headers: {
        Origin: ADMIN_ORIGIN,
        'Access-Control-Request-Method': 'POST',
        'Access-Control-Request-Headers': 'authorization,content-type',
      },
    })
    assert.ok([200, 204].includes(response.status), `unexpected preflight status ${response.status}`)
    assert.equal(response.headers.get('access-control-allow-origin'), ADMIN_ORIGIN)
  })

  await step('wrong password is rejected with 40101', async () => {
    await api('POST', '/auth/login', {
      body: { username: ADMIN_USERNAME, password: `${ADMIN_PASSWORD}-wrong` },
      expectStatus: 401,
      expectCode: 40101,
    })
  })

  await step('bootstrap admin login and /auth/me', async () => {
    const loginData = await login(ADMIN_USERNAME, ADMIN_PASSWORD)
    adminToken = loginData.token
    assert.ok(adminToken)
    const me = await api('GET', '/auth/me', { token: adminToken })
    adminId = me.user.id
    assert.ok(adminId)
    assert.ok(me.roles.includes('ADMIN'))
  })

  await step('admin creates a student role with required permissions and a student user', async () => {
    const permissions = await api('GET', '/permissions', { token: adminToken })
    const permissionIdByCode = new Map(permissions.map((item) => [item.code, item.id]))
    const requiredCodes = [
      'area:read',
      'vehicle:read',
      'reservation:self',
      'rental:self',
      'fault:create',
      'file:upload',
      'file:read',
    ]
    for (const code of requiredCodes) {
      assert.ok(permissionIdByCode.has(code), `missing seeded permission ${code}`)
    }
    const role = await api('POST', '/roles', {
      token: adminToken,
      body: { code: `ITUSER_${runId}`, name: '集成测试用户', description: 'stage7 integration role' },
    })
    const permissionIds = requiredCodes.map((code) => permissionIdByCode.get(code))
    const updatedRole = await api('PUT', `/roles/${role.id}/permissions`, {
      token: adminToken,
      body: { permissionIds },
    })
    assert.equal(updatedRole.permissionIds.length, requiredCodes.length)
    const username = `it_${runId}`
    const user = await api('POST', '/users', {
      token: adminToken,
      body: {
        username,
        password: USER_PASSWORD,
        displayName: '集成测试学生',
        roleIds: [role.id],
      },
    })
    assert.equal(user.username, username)
    studentId = user.id
    const loginData = await login(username, USER_PASSWORD)
    studentToken = loginData.token
    assert.ok(studentToken)
    assert.ok(!loginData.roles.includes('ADMIN'))
    assert.ok(loginData.permissions.includes('reservation:self'))
  })

  await step('student cannot call admin user-management endpoints', async () => {
    await api('GET', '/users', {
      token: studentToken,
      expectStatus: 403,
      expectCode: 40301,
    })
  })

  await step('admin creates source/destination stations with GCJ-02 boundaries', async () => {
    const sourceBoundary = [
      { lng: BASE_LNG, lat: BASE_LAT },
      { lng: BASE_LNG + 0.01, lat: BASE_LAT },
      { lng: BASE_LNG + 0.005, lat: BASE_LAT + 0.01 },
    ]
    const destBoundary = [
      { lng: BASE_LNG + 0.02, lat: BASE_LAT },
      { lng: BASE_LNG + 0.03, lat: BASE_LAT },
      { lng: BASE_LNG + 0.025, lat: BASE_LAT + 0.01 },
    ]
    sourceArea = await api('POST', '/areas', {
      token: adminToken,
      body: { name: `IT调出站-${runId}`, areaType: 'STATION', boundary: sourceBoundary, capacity: 10 },
    })
    destArea = await api('POST', '/areas', {
      token: adminToken,
      body: { name: `IT调入站-${runId}`, areaType: 'STATION', boundary: destBoundary, capacity: 10 },
    })
    assert.ok(sourceArea.id)
    assert.ok(destArea.id)
  })

  await step('admin creates four vehicles and reports their status inside source station', async () => {
    for (let index = 0; index < 4; index += 1) {
      const vehicle = await api('POST', '/vehicles', {
        token: adminToken,
        body: {
          vehicleNo: `IT-${runId}-${index}`,
          currentAreaId: sourceArea.id,
        },
      })
      const status = await api('POST', `/vehicles/${vehicle.id}/status`, {
        token: adminToken,
        body: {
          longitude: SOURCE_CENTER.lng,
          latitude: SOURCE_CENTER.lat,
          batteryLevel: 85,
          faultFlag: 0,
          reportedAt: localNow(),
          dataSource: 'MANUAL',
        },
      })
      assert.equal(status.currentAreaId, sourceArea.id)
      sourceVehicles.push({ id: vehicle.id, vehicleNo: vehicle.vehicleNo, status })
    }
    const live = await api('GET', `/vehicles/live?areaId=${sourceArea.id}&batteryMin=30`, {
      token: studentToken,
    })
    assert.equal(live.length, 4)
  })

  await step('student reserves a vehicle, starts rental and returns inside allowed area', async () => {
    const target = sourceVehicles[0]
    const reservation = await api('POST', '/reservations', {
      token: studentToken,
      body: { vehicleId: target.id, areaId: sourceArea.id },
    })
    assert.equal(reservation.status, 'ACTIVE')
    const rental = await api('POST', '/rentals', {
      token: studentToken,
      body: { vehicleId: target.id, reservationId: reservation.id },
    })
    assert.equal(rental.status, 'IN_PROGRESS')
    const finished = await api('POST', `/rentals/${rental.id}/finish`, {
      token: studentToken,
      body: { longitude: SOURCE_CENTER.lng, latitude: SOURCE_CENTER.lat },
    })
    assert.equal(finished.withinAllowedArea, true)
    assert.equal(finished.rental.status, 'COMPLETED')
  })

  await step('returning outside allowed parking creates an ILLEGAL_PARKING alert', async () => {
    const target = sourceVehicles[1]
    const rental = await api('POST', '/rentals', {
      token: studentToken,
      body: { vehicleId: target.id },
    })
    const finished = await api('POST', `/rentals/${rental.id}/finish`, {
      token: studentToken,
      body: { longitude: OUTSIDE_POINT.lng, latitude: OUTSIDE_POINT.lat },
    })
    assert.equal(finished.withinAllowedArea, false)
    assert.ok(finished.alertId)
    violationAlertId = finished.alertId
    // Put the vehicle back at the station so later inventory/dispatch checks are deterministic.
    const restored = await api('POST', `/vehicles/${target.id}/status`, {
      token: adminToken,
      body: {
        longitude: SOURCE_CENTER.lng,
        latitude: SOURCE_CENTER.lat,
        batteryLevel: 80,
        faultFlag: 0,
        reportedAt: localNow(),
        dataSource: 'MANUAL',
      },
    })
    assert.equal(restored.currentAreaId, sourceArea.id)
  })

  await step('fault report auto-creates a work order; assign/start/complete/verify closes the loop', async () => {
    const target = sourceVehicles[2]
    const report = await api('POST', '/fault-reports', {
      token: studentToken,
      body: {
        vehicleId: target.id,
        faultType: 'BRAKE',
        description: '集成测试：刹车异响',
        longitude: SOURCE_CENTER.lng,
        latitude: SOURCE_CENTER.lat,
      },
    })
    assert.equal(report.status, 'IN_WORK_ORDER')
    const page = await api(
      'GET',
      `/work-orders?page=1&size=20&vehicleId=${target.id}&sourceType=FAULT_REPORT`,
      { token: adminToken },
    )
    assert.ok(page.list.length >= 1)
    const order = page.list.find((item) => item.sourceId === report.id) || page.list[0]
    faultWorkOrderId = order.id
    assert.equal(order.status, 'PENDING')
    await api('POST', `/work-orders/${order.id}/assign`, {
      token: adminToken,
      body: { assigneeId: studentId },
    })
    const started = await api('POST', `/work-orders/${order.id}/transitions`, {
      token: adminToken,
      body: { action: 'START' },
    })
    assert.equal(started.status, 'REPAIRING')
    const completed = await api('POST', `/work-orders/${order.id}/transitions`, {
      token: adminToken,
      body: { action: 'COMPLETE', repairResult: '集成测试：已更换刹车片' },
    })
    assert.equal(completed.status, 'PENDING_VERIFY')
    const verified = await api('POST', `/work-orders/${order.id}/transitions`, {
      token: adminToken,
      body: { action: 'VERIFY' },
    })
    assert.equal(verified.status, 'COMPLETED')
    const detail = await api('GET', `/work-orders/${order.id}`, { token: adminToken })
    assert.ok(detail.logs.length >= 5)
    assert.equal(detail.logs[0].action, 'CREATE')
    assert.equal(detail.logs[detail.logs.length - 1].action, 'VERIFY')
    const vehiclePage = await api('GET', `/vehicles?page=1&size=20&keyword=${target.vehicleNo}`, {
      token: adminToken,
    })
    assert.equal(vehiclePage.list[0].faultFlag, 0)
  })

  await step('inspection and battery-swap flows persist and update vehicle state', async () => {
    const inspection = await api('POST', '/inspections', {
      token: adminToken,
      body: {
        vehicleId: sourceVehicles[2].id,
        inspectionResult: 'NORMAL',
        issueDescription: '集成测试巡检正常',
      },
    })
    assert.equal(inspection.inspectionResult, 'NORMAL')
    const oldBattery = await api('POST', '/batteries', {
      token: adminToken,
      body: { batteryNo: `IT-BAT-OLD-${runId}`, status: 'IDLE' },
    })
    const newBattery = await api('POST', '/batteries', {
      token: adminToken,
      body: { batteryNo: `IT-BAT-NEW-${runId}`, status: 'IDLE' },
    })
    const target = sourceVehicles[3]
    await api('PUT', `/vehicles/${target.id}`, {
      token: adminToken,
      body: { currentBatteryId: oldBattery.id },
    })
    const swap = await api('POST', '/battery-swaps', {
      token: adminToken,
      body: {
        vehicleId: target.id,
        oldBatteryId: oldBattery.id,
        newBatteryId: newBattery.id,
        newBatteryLevel: 95,
        areaId: sourceArea.id,
      },
    })
    assert.equal(swap.newBatteryId, newBattery.id)
    const vehiclePage = await api('GET', `/vehicles?page=1&size=20&keyword=${target.vehicleNo}`, {
      token: adminToken,
    })
    assert.equal(vehiclePage.list[0].currentBatteryId, newBattery.id)
    assert.equal(vehiclePage.list[0].batteryLevel, 95)
  })

  await step('dispatch inventory, generation, adjustment, confirm and reject work together', async () => {
    const inventory = await api('GET', '/dispatch/inventory', { token: adminToken })
    const sourceInventory = inventory.find((item) => item.areaId === sourceArea.id)
    const destInventory = inventory.find((item) => item.areaId === destArea.id)
    assert.ok(sourceInventory)
    assert.ok(destInventory)
    assert.ok(sourceInventory.available >= 4)
    assert.equal(destInventory.available, 0)
    const generated = await api('POST', '/dispatch/plans/generate', {
      token: adminToken,
      body: {
        areaIds: [sourceArea.id, destArea.id],
        ruleOverrides: { shortageThreshold: 2, surplusThreshold: 3, minBatteryLevel: 30 },
      },
    })
    assert.ok(generated.plan)
    assert.ok(generated.plan.items.length >= 1)
    const planId = generated.plan.id
    const adjusted = await api('PUT', `/dispatch/plans/${planId}`, {
      token: adminToken,
      body: {
        items: [
          {
            fromAreaId: sourceArea.id,
            toAreaId: destArea.id,
            vehicleId: sourceVehicles[0].id,
            reason: '集成测试调整',
          },
        ],
      },
    })
    assert.equal(adjusted.items.length, 1)
    const confirmed = await api('POST', `/dispatch/plans/${planId}/confirm`, {
      token: adminToken,
      body: {},
    })
    assert.equal(confirmed.status, 'CONFIRMED')
    const second = await api('POST', '/dispatch/plans/generate', {
      token: adminToken,
      body: {
        areaIds: [sourceArea.id, destArea.id],
        ruleOverrides: { shortageThreshold: 2, surplusThreshold: 3, minBatteryLevel: 30 },
      },
    })
    const rejected = await api('POST', `/dispatch/plans/${second.plan.id}/reject`, {
      token: adminToken,
      body: { reason: '集成测试驳回' },
    })
    assert.equal(rejected.status, 'REJECTED')
  })

  await step('alerts can be queried, handled and manually registered', async () => {
    const alerts = await api('GET', '/alerts?page=1&size=20&alertType=ILLEGAL_PARKING&status=OPEN', {
      token: adminToken,
    })
    assert.ok(alerts.list.some((item) => item.id === violationAlertId))
    const handled = await api('POST', `/alerts/${violationAlertId}/handle`, {
      token: adminToken,
      body: { status: 'HANDLED', handleResult: '集成测试已处理' },
    })
    assert.equal(handled.status, 'HANDLED')
    const manual = await api('POST', '/alerts', {
      token: adminToken,
      body: {
        alertType: 'CHARGING_ANOMALY',
        vehicleId: sourceVehicles[0].id,
        areaId: sourceArea.id,
        description: '集成测试：充电区异常',
      },
    })
    assert.equal(manual.alertType, 'CHARGING_ANOMALY')
    assert.equal(manual.status, 'OPEN')
    const confirmed = await api('POST', `/alerts/${manual.id}/handle`, {
      token: adminToken,
      body: { status: 'CONFIRMED' },
    })
    assert.equal(confirmed.status, 'CONFIRMED')
  })

  await step('dashboard overview aggregates rental, work-order and dispatch data', async () => {
    const today = localDate()
    const overview = await api(
      'GET',
      `/dashboard/overview?startDate=${today}&endDate=${today}`,
      { token: adminToken },
    )
    assert.equal(overview.period.startDate, today)
    assert.equal(typeof overview.vehicleUsageRate, 'number')
    assert.ok(overview.faultFrequency >= 1)
    assert.ok(overview.stationSupplyDemand.length >= 2)
    assert.ok(overview.workOrderStats.total >= 1)
    assert.ok(overview.dispatchStats.planCount >= 2)
  })

  await step('authenticated image upload and download round-trip', async () => {
    const form = new FormData()
    const pngHeader = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])
    form.append('file', new Blob([pngHeader, 'integration-image-bytes'], { type: 'image/png' }), `it-${runId}.png`)
    const file = await api('POST', '/files', { token: adminToken, body: form })
    fileId = file.id
    const response = await fetch(`${BASE_URL}/files/${fileId}`, {
      headers: { Authorization: `Bearer ${adminToken}` },
    })
    assert.equal(response.status, 200)
    assert.equal(response.headers.get('content-type'), 'image/png')
    const bytes = Buffer.from(await response.arrayBuffer()).toString('utf8')
    assert.ok(bytes.includes('integration-image-bytes'))
  })

  console.log(`\nIntegration workflow finished: ${results.length} steps passed`)
  console.log(`runId=${runId}, sourceArea=${sourceArea.id}, destArea=${destArea.id}`)
}

main().catch(() => {
  console.error(`\nIntegration workflow FAILED after ${results.length} step(s)`)
  process.exit(1)
})
