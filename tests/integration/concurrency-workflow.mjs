#!/usr/bin/env node
/**
 * Stage 7 concurrency and consistency workflow.
 *
 * Usage:
 *   BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=... ADMIN_PASSWORD=... \
 *   node tests/integration/concurrency-workflow.mjs
 *
 * Uses an isolated/prepared test database with a bootstrap admin. Creates test data only.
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
const USER_PASSWORD = process.env.TEST_USER_PASSWORD || `Cc#${runId}`
// Use a coordinate range disjoint from other test scripts so geofence results stay deterministic.
const RUN_OFFSET = (Number.parseInt(runId, 36) % 800) + 1
const BASE_LNG = 102.0 + RUN_OFFSET * 0.001
const BASE_LAT = 29.0 + RUN_OFFSET * 0.001
const SOURCE_CENTER = { lng: BASE_LNG + 0.005, lat: BASE_LAT + 0.003 }
const DEST_CENTER = { lng: BASE_LNG + 0.025, lat: BASE_LAT + 0.003 }

async function rawApi(method, path, options = {}) {
  const { token, body } = options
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
  const response = await fetch(`${BASE_URL}${path}`, { method, headers, body: requestBody })
  const text = await response.text()
  let payload = null
  try {
    payload = text ? JSON.parse(text) : null
  } catch {
    payload = null
  }
  return { status: response.status, payload, text }
}

async function api(method, path, options = {}) {
  const { expectStatus = 200, expectCode = 0 } = options
  const result = await rawApi(method, path, options)
  if (result.status !== expectStatus) {
    throw new Error(
      `${method} ${path}: expected HTTP ${expectStatus}, got ${result.status}: ${result.text.slice(0, 400)}`,
    )
  }
  if (!result.payload || result.payload.code !== expectCode) {
    throw new Error(`${method} ${path}: expected code ${expectCode}, got ${result.text.slice(0, 400)}`)
  }
  return result.payload.data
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
const vehicles = []

function summarize(responses) {
  const isSuccess = (item) => item.status === 200 && item.payload?.code === 0
  const isConflict = (item) =>
    item.status === 409 &&
    typeof item.payload?.code === 'number' &&
    String(item.payload.code).startsWith('409')
  return {
    success: responses.filter(isSuccess),
    conflicts: responses.filter(isConflict),
    other: responses.filter((item) => !isSuccess(item) && !isConflict(item)),
  }
}

function rawErrors(responses) {
  return responses
    .filter((item) => !(item.status === 200 && item.payload?.code === 0))
    .map((item) => `${item.status}:${item.payload?.code ?? 'non-json'}:${item.payload?.message ?? ''}`)
    .slice(0, 5)
}

async function main() {
  await step('bootstrap admin login and create a student user', async () => {
    const loginData = await login(ADMIN_USERNAME, ADMIN_PASSWORD)
    adminToken = loginData.token
    const me = await api('GET', '/auth/me', { token: adminToken })
    adminId = me.user.id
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
      body: {
        code: `CCTUSER_${runId}`,
        name: '并发测试用户',
        description: 'stage7 concurrency role',
      },
    })
    await api('PUT', `/roles/${role.id}/permissions`, {
      token: adminToken,
      body: { permissionIds: requiredCodes.map((code) => permissionIdByCode.get(code)) },
    })
    const username = `cc_${runId}`
    const studentUser = await api('POST', '/users', {
      token: adminToken,
      body: { username, password: USER_PASSWORD, displayName: '并发测试学生', roleIds: [role.id] },
    })
    studentId = studentUser.id
    const studentLogin = await login(username, USER_PASSWORD)
    studentToken = studentLogin.token
    assert.ok(studentToken && !studentLogin.roles.includes('ADMIN'))
  })

  await step('create disjoint source/destination stations and four vehicles', async () => {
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
      body: { name: `并发调出站-${runId}`, areaType: 'STATION', boundary: sourceBoundary, capacity: 20 },
    })
    destArea = await api('POST', '/areas', {
      token: adminToken,
      body: { name: `并发调入站-${runId}`, areaType: 'STATION', boundary: destBoundary, capacity: 20 },
    })
    for (let index = 0; index < 4; index += 1) {
      const vehicle = await api('POST', '/vehicles', {
        token: adminToken,
        body: { vehicleNo: `CC-${runId}-${index}`, currentAreaId: sourceArea.id },
      })
      const status = await api('POST', `/vehicles/${vehicle.id}/status`, {
        token: adminToken,
        body: {
          longitude: SOURCE_CENTER.lng,
          latitude: SOURCE_CENTER.lat,
          batteryLevel: 80,
          faultFlag: 0,
          reportedAt: new Date().toISOString().slice(0, 19),
          dataSource: 'MANUAL',
        },
      })
      assert.equal(status.currentAreaId, sourceArea.id)
      vehicles.push({ id: vehicle.id, vehicleNo: vehicle.vehicleNo })
    }
  })

  await step('concurrent reservations for one vehicle allow exactly one active reservation', async () => {
    const target = vehicles[0]
    const tokens = Array.from({ length: 12 }, (_, index) => (index % 2 === 0 ? adminToken : studentToken))
    const responses = await Promise.all(
      tokens.map((token) =>
        rawApi('POST', '/reservations', { token, body: { vehicleId: target.id, areaId: sourceArea.id } }),
      ),
    )
    const { success, conflicts, other } = summarize(responses)
    assert.equal(success.length, 1, `expected 1 success, got ${rawErrors(responses).join(' | ')}`)
    assert.equal(conflicts.length, 11)
    assert.equal(other.length, 0)
    const winnerIndex = responses.findIndex((item) => item === success[0])
    const winnerToken = tokens[winnerIndex]
    const active = await api(
      'GET',
      `/reservations?page=1&size=50&vehicleId=${target.id}&status=ACTIVE`,
      { token: adminToken },
    )
    assert.equal(active.total, 1)
    await api('POST', `/reservations/${success[0].payload.data.id}/cancel`, { token: winnerToken })
  })

  await step('concurrent direct rentals and duplicate finish are serialized', async () => {
    const target = vehicles[1]
    const rentalResponses = await Promise.all(
      Array.from({ length: 12 }, () =>
        rawApi('POST', '/rentals', { token: adminToken, body: { vehicleId: target.id } }),
      ),
    )
    const rentalSuccess = rentalResponses.filter(
      (item) => item.status === 200 && item.payload?.code === 0,
    )
    const rentalConflicts = rentalResponses.filter(
      (item) => item.status === 409 && item.payload?.code === 40901,
    )
    assert.equal(rentalSuccess.length, 1, `expected 1 rental success: ${rawErrors(rentalResponses)}`)
    assert.equal(rentalConflicts.length, 11)
    const rentalId = rentalSuccess[0].payload.data.id
    const active = await api('GET', `/rentals?page=1&size=50&vehicleId=${target.id}&status=IN_PROGRESS`, {
      token: adminToken,
    })
    assert.equal(active.total, 1)

    const finishResponses = await Promise.all(
      Array.from({ length: 8 }, () =>
        rawApi('POST', `/rentals/${rentalId}/finish`, {
          token: adminToken,
          body: { longitude: SOURCE_CENTER.lng, latitude: SOURCE_CENTER.lat },
        }),
      ),
    )
    const finishSummary = summarize(finishResponses)
    assert.equal(finishSummary.success.length, 1, `expected 1 finish success: ${rawErrors(finishResponses)}`)
    assert.equal(finishSummary.conflicts.length, 7)
    const completed = await api('GET', `/rentals?page=1&size=50&vehicleId=${target.id}&status=COMPLETED`, {
      token: adminToken,
    })
    assert.equal(completed.total, 1)
  })

  await step('concurrent starts of one reservation allow exactly one in-progress rental', async () => {
    const target = vehicles[2]
    const reservation = await api('POST', '/reservations', {
      token: adminToken,
      body: { vehicleId: target.id },
    })
    const startResponses = await Promise.all(
      Array.from({ length: 10 }, () =>
        rawApi('POST', '/rentals', {
          token: adminToken,
          body: { vehicleId: target.id, reservationId: reservation.id },
        }),
      ),
    )
    const startSummary = summarize(startResponses)
    assert.equal(startSummary.success.length, 1, `expected 1 start success: ${rawErrors(startResponses)}`)
    assert.equal(startSummary.conflicts.length, 9)
    const converted = await api(
      'GET',
      `/reservations?page=1&size=50&vehicleId=${target.id}&status=CONVERTED`,
      { token: adminToken },
    )
    assert.equal(converted.total, 1)
    const active = await api('GET', `/rentals?page=1&size=50&vehicleId=${target.id}&status=IN_PROGRESS`, {
      token: adminToken,
    })
    assert.equal(active.total, 1)
    const rentalId = startSummary.success[0].payload.data.id
    await api('POST', `/rentals/${rentalId}/finish`, {
      token: adminToken,
      body: { longitude: SOURCE_CENTER.lng, latitude: SOURCE_CENTER.lat },
    })
  })

  await step('concurrent work-order transitions allow one state change and one log entry', async () => {
    const target = vehicles[3]
    const report = await api('POST', '/fault-reports', {
      token: studentToken,
      body: {
        vehicleId: target.id,
        faultType: 'BRAKE',
        description: '并发测试：刹车异常',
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
    await api('POST', `/work-orders/${order.id}/assign`, {
      token: adminToken,
      body: { assigneeId: studentId },
    })
    const transitionResponses = await Promise.all(
      Array.from({ length: 10 }, () =>
        rawApi('POST', `/work-orders/${order.id}/transitions`, {
          token: adminToken,
          body: { action: 'START' },
        }),
      ),
    )
    const transitionSummary = summarize(transitionResponses)
    assert.equal(transitionSummary.success.length, 1, `expected 1 transition success: ${rawErrors(transitionResponses)}`)
    assert.equal(transitionSummary.conflicts.length, 9)
    const detail = await api('GET', `/work-orders/${order.id}`, { token: adminToken })
    assert.equal(detail.workOrder.status, 'REPAIRING')
    assert.equal(detail.logs.filter((log) => log.action === 'START').length, 1)
    await api('POST', `/work-orders/${order.id}/transitions`, {
      token: adminToken,
      body: { action: 'COMPLETE', repairResult: '并发测试：已修复' },
    })
    await api('POST', `/work-orders/${order.id}/transitions`, {
      token: adminToken,
      body: { action: 'VERIFY' },
    })
  })

  await step('concurrent alert handling allows exactly one transition', async () => {
    const alert = await api('POST', '/alerts', {
      token: adminToken,
      body: {
        alertType: 'CHARGING_ANOMALY',
        vehicleId: vehicles[0].id,
        areaId: sourceArea.id,
        description: '并发测试：充电异常',
      },
    })
    const handleResponses = await Promise.all(
      Array.from({ length: 10 }, () =>
        rawApi('POST', `/alerts/${alert.id}/handle`, {
          token: adminToken,
          body: { status: 'HANDLED', handleResult: '并发测试：已处理' },
        }),
      ),
    )
    const summary = summarize(handleResponses)
    assert.equal(summary.success.length, 1, `expected 1 handle success: ${rawErrors(handleResponses)}`)
    assert.equal(summary.conflicts.length, 9)
    const detail = await api('GET', `/alerts/${alert.id}`, { token: adminToken })
    assert.equal(detail.status, 'HANDLED')
  })

  await step('concurrent dispatch plan confirm/reject allow exactly one decision each', async () => {
    const generated = await api('POST', '/dispatch/plans/generate', {
      token: adminToken,
      body: {
        areaIds: [sourceArea.id, destArea.id],
        ruleOverrides: { shortageThreshold: 2, surplusThreshold: 2, minBatteryLevel: 30 },
      },
    })
    assert.ok(generated.plan, generated.message)
    assert.ok(generated.plan.items.length >= 1)
    const planId = generated.plan.id
    const confirmResponses = await Promise.all(
      Array.from({ length: 12 }, () =>
        rawApi('POST', `/dispatch/plans/${planId}/confirm`, { token: adminToken, body: {} }),
      ),
    )
    const confirmSummary = summarize(confirmResponses)
    assert.equal(confirmSummary.success.length, 1, `expected 1 confirm success: ${rawErrors(confirmResponses)}`)
    assert.equal(confirmSummary.conflicts.length, 11)
    const confirmed = await api('GET', `/dispatch/plans/${planId}`, { token: adminToken })
    assert.equal(confirmed.status, 'CONFIRMED')

    const second = await api('POST', '/dispatch/plans/generate', {
      token: adminToken,
      body: {
        areaIds: [sourceArea.id, destArea.id],
        ruleOverrides: { shortageThreshold: 2, surplusThreshold: 2, minBatteryLevel: 30 },
      },
    })
    assert.ok(second.plan, second.message)
    const rejectResponses = await Promise.all(
      Array.from({ length: 12 }, () =>
        rawApi('POST', `/dispatch/plans/${second.plan.id}/reject`, {
          token: adminToken,
          body: { reason: '并发测试驳回' },
        }),
      ),
    )
    const rejectSummary = summarize(rejectResponses)
    assert.equal(rejectSummary.success.length, 1, `expected 1 reject success: ${rawErrors(rejectResponses)}`)
    assert.equal(rejectSummary.conflicts.length, 11)
    const rejected = await api('GET', `/dispatch/plans/${second.plan.id}`, { token: adminToken })
    assert.equal(rejected.status, 'REJECTED')
  })

  await step('station inventory matches vehicle detail counts', async () => {
    const inventory = await api('GET', '/dispatch/inventory', { token: adminToken })
    const sourceInventory = inventory.find((item) => item.areaId === sourceArea.id)
    const destInventory = inventory.find((item) => item.areaId === destArea.id)
    assert.ok(sourceInventory && destInventory)
    const vehiclePage = await api(
      'GET',
      `/vehicles?page=1&size=100&areaId=${sourceArea.id}`,
      { token: adminToken },
    )
    const list = vehiclePage.list
    const expected = {
      total: list.length,
      available: list.filter((v) => v.status === 'AVAILABLE' && (v.faultFlag ?? 0) === 0).length,
      reserved: list.filter((v) => v.status === 'RESERVED').length,
      inUse: list.filter((v) => v.status === 'IN_USE').length,
      fault: list.filter((v) => v.status === 'FAULT').length,
      lowBattery: list.filter((v) => v.batteryLevel != null && v.batteryLevel < 30).length,
    }
    assert.deepEqual(
      {
        total: sourceInventory.total,
        available: sourceInventory.available,
        reserved: sourceInventory.reserved,
        inUse: sourceInventory.inUse,
        fault: sourceInventory.fault,
        lowBattery: sourceInventory.lowBattery,
      },
      expected,
    )
    assert.equal(destInventory.total, 0)
  })

  console.log(`\nConcurrency workflow finished: ${results.length} steps passed`)
  console.log(`runId=${runId}, sourceArea=${sourceArea.id}, destArea=${destArea.id}`)
}

main().catch(() => {
  console.error(`\nConcurrency workflow FAILED after ${results.length} step(s)`)
  process.exit(1)
})
