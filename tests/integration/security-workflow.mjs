#!/usr/bin/env node
/**
 * Stage 7 security baseline workflow.
 *
 * Usage:
 *   BASE_URL=http://localhost:8080/api/v1 ADMIN_USERNAME=... ADMIN_PASSWORD=... \
 *   node tests/integration/security-workflow.mjs
 *
 * Run only against an isolated/prepared test database with a bootstrap admin.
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
const USER_PASSWORD = process.env.TEST_USER_PASSWORD || `Sc#${runId}`
const RUN_OFFSET = (Number.parseInt(runId, 36) % 800) + 1
const BASE_LNG = 101.0 + RUN_OFFSET * 0.001
const BASE_LAT = 28.0 + RUN_OFFSET * 0.001
const CENTER = { lng: BASE_LNG + 0.005, lat: BASE_LAT + 0.003 }

async function rawApi(method, path, options = {}) {
  const { token, body, headers: extraHeaders = {} } = options
  const headers = { ...extraHeaders }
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
  return { status: response.status, payload, text, headers: response.headers }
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
let roleId
let areaId
let vehicle1
let vehicle2

async function main() {
  await step('bootstrap admin login and create student role/user', async () => {
    const loginData = await api('POST', '/auth/login', { body: { username: ADMIN_USERNAME, password: ADMIN_PASSWORD } })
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
      body: { code: `SCTUSER_${runId}`, name: '安全测试用户', description: 'stage7 security role' },
    })
    roleId = role.id
    await api('PUT', `/roles/${roleId}/permissions`, {
      token: adminToken,
      body: { permissionIds: requiredCodes.map((code) => permissionIdByCode.get(code)) },
    })
    const username = `sc_${runId}`
    const user = await api('POST', '/users', {
      token: adminToken,
      body: { username, password: USER_PASSWORD, displayName: '安全测试学生', roleIds: [roleId] },
    })
    studentId = user.id
    const studentLogin = await api('POST', '/auth/login', { body: { username, password: USER_PASSWORD } })
    studentToken = studentLogin.token
    assert.ok(studentToken && !studentLogin.roles.includes('ADMIN'))
  })

  await step('unauthenticated, invalid and tampered tokens are rejected', async () => {
    await api('GET', '/users', { expectStatus: 401, expectCode: 40101 })
    await api('GET', '/auth/me', { token: 'invalid.token.value', expectStatus: 401, expectCode: 40101 })
    const parts = adminToken.split('.')
    const last = parts[2]
    parts[2] = `${last.slice(0, -2)}${last.slice(-2) === 'AA' ? 'BB' : 'AA'}`
    await api('GET', '/auth/me', { token: parts.join('.'), expectStatus: 401, expectCode: 40101 })
    await api('POST', '/auth/login', {
      body: { username: ADMIN_USERNAME, password: `${ADMIN_PASSWORD}-wrong` },
      expectStatus: 401,
      expectCode: 40101,
    })
    await api('POST', '/auth/login', {
      body: { username: `' OR '1'='1`, password: 'x' },
      expectStatus: 401,
      expectCode: 40101,
    })
  })

  await step('CORS allows only configured origins', async () => {
    const allowed = await rawApi('OPTIONS', '/auth/login', {
      headers: {
        Origin: 'http://127.0.0.1:5173',
        'Access-Control-Request-Method': 'POST',
        'Access-Control-Request-Headers': 'authorization,content-type',
      },
    })
    assert.ok([200, 204].includes(allowed.status), `unexpected allowed preflight status ${allowed.status}`)
    assert.equal(allowed.headers.get('access-control-allow-origin'), 'http://127.0.0.1:5173')
    const denied = await rawApi('OPTIONS', '/auth/login', {
      headers: {
        Origin: 'http://evil.example',
        'Access-Control-Request-Method': 'POST',
        'Access-Control-Request-Headers': 'authorization,content-type',
      },
    })
    assert.notEqual(denied.headers.get('access-control-allow-origin'), 'http://evil.example')
  })

  await step('security headers, stateless CSRF posture and XSS payload handling are safe', async () => {
    const health = await rawApi('GET', '/health')
    assert.equal(health.headers.get('x-content-type-options'), 'nosniff')
    assert.ok(health.headers.get('x-frame-options'), 'missing X-Frame-Options header')

    const csrfBody = {
      name: `CSRF-${runId}`,
      areaType: 'STATION',
      boundary: [
        { lng: BASE_LNG - 0.03, lat: BASE_LAT },
        { lng: BASE_LNG - 0.02, lat: BASE_LAT },
        { lng: BASE_LNG - 0.025, lat: BASE_LAT + 0.01 },
      ],
    }
    const csrfAttempt = await rawApi('POST', '/areas', {
      body: csrfBody,
      headers: { Cookie: 'JSESSIONID=forged-session', Origin: 'http://evil.example' },
    })
    assert.ok([401, 403].includes(csrfAttempt.status), `unexpected cross-site status ${csrfAttempt.status}`)
    assert.notEqual(csrfAttempt.payload?.code, 0)
    const statelessAttempt = await rawApi('POST', '/areas', {
      body: csrfBody,
      headers: { Cookie: 'JSESSIONID=forged-session' },
    })
    assert.equal(statelessAttempt.status, 401)
    assert.equal(statelessAttempt.payload?.code, 40101)

    const xssName = `XSS-<script>alert(1)</script>-${runId}`
    const xssArea = await api('POST', '/areas', {
      token: adminToken,
      body: { ...csrfBody, name: xssName, capacity: 1 },
    })
    assert.equal(xssArea.name, xssName)
    const rawList = await rawApi('GET', `/areas?page=1&size=20&keyword=${encodeURIComponent('XSS-')}`, {
      token: adminToken,
    })
    assert.equal(rawList.status, 200)
    assert.ok((rawList.headers.get('content-type') || '').includes('application/json'))
    assert.ok(Array.isArray(rawList.payload?.data?.list))
  })

  await step('student is denied admin and management endpoints', async () => {
    await api('GET', '/users', { token: studentToken, expectStatus: 403, expectCode: 40301 })
    await api('POST', '/areas', {
      token: studentToken,
      body: {
        name: '越权区域',
        areaType: 'STATION',
        boundary: [
          { lng: 101, lat: 28 },
          { lng: 101.01, lat: 28 },
          { lng: 101.005, lat: 28.01 },
        ],
      },
      expectStatus: 403,
      expectCode: 40301,
    })
    await api('GET', '/dispatch/inventory', { token: studentToken, expectStatus: 403, expectCode: 40301 })
    await api('POST', '/alerts', {
      token: studentToken,
      body: {
        alertType: 'CHARGING_ANOMALY',
        vehicleId: 1,
        description: '越权告警',
      },
      expectStatus: 403,
      expectCode: 40301,
    })
    await api('GET', '/vehicles/live', { token: studentToken })
  })

  await step('admin prepares campus-disjoint test data', async () => {
    const boundary = [
      { lng: BASE_LNG, lat: BASE_LAT },
      { lng: BASE_LNG + 0.01, lat: BASE_LAT },
      { lng: BASE_LNG + 0.005, lat: BASE_LAT + 0.01 },
    ]
    const area = await api('POST', '/areas', {
      token: adminToken,
      body: { name: `安全测试站-${runId}`, areaType: 'STATION', boundary, capacity: 10 },
    })
    areaId = area.id
    vehicle1 = await api('POST', '/vehicles', {
      token: adminToken,
      body: { vehicleNo: `SC-${runId}-1`, currentAreaId: areaId },
    })
    vehicle2 = await api('POST', '/vehicles', {
      token: adminToken,
      body: { vehicleNo: `SC-${runId}-2`, currentAreaId: areaId },
    })
    await api('POST', `/vehicles/${vehicle1.id}/status`, {
      token: adminToken,
      body: {
        longitude: CENTER.lng,
        latitude: CENTER.lat,
        batteryLevel: 80,
        faultFlag: 0,
        reportedAt: new Date().toISOString().slice(0, 19),
        dataSource: 'MANUAL',
      },
    })
    await api('POST', `/vehicles/${vehicle2.id}/status`, {
      token: adminToken,
      body: {
        longitude: CENTER.lng,
        latitude: CENTER.lat,
        batteryLevel: 80,
        faultFlag: 0,
        reportedAt: new Date().toISOString().slice(0, 19),
        dataSource: 'MANUAL',
      },
    })
    await api('POST', `/vehicles/${vehicle1.id}/status`, {
      token: studentToken,
      body: {
        longitude: CENTER.lng,
        latitude: CENTER.lat,
        batteryLevel: 80,
        faultFlag: 0,
        reportedAt: new Date().toISOString().slice(0, 19),
        dataSource: 'MANUAL',
      },
      expectStatus: 403,
      expectCode: 40301,
    })
  })

  await step('self-data isolation blocks cross-user reservation/rental access', async () => {
    const reservation = await api('POST', '/reservations', {
      token: adminToken,
      body: { vehicleId: vehicle1.id },
    })
    const studentReservations = await api('GET', '/reservations?page=1&size=100', { token: studentToken })
    assert.ok(!studentReservations.list.some((item) => item.id === reservation.id))
    await api('POST', `/reservations/${reservation.id}/cancel`, {
      token: studentToken,
      expectStatus: 403,
      expectCode: 40301,
    })
    const stillActive = await api(
      'GET',
      `/reservations?page=1&size=20&vehicleId=${vehicle1.id}&status=ACTIVE`,
      { token: adminToken },
    )
    assert.equal(stillActive.total, 1)

    const rental = await api('POST', '/rentals', {
      token: adminToken,
      body: { vehicleId: vehicle1.id, reservationId: reservation.id },
    })
    const studentRentals = await api('GET', '/rentals?page=1&size=100', { token: studentToken })
    assert.ok(!studentRentals.list.some((item) => item.id === rental.id))
    await api('POST', `/rentals/${rental.id}/finish`, {
      token: studentToken,
      body: { longitude: CENTER.lng, latitude: CENTER.lat },
      expectStatus: 403,
      expectCode: 40301,
    })
    await api('POST', `/rentals/${rental.id}/finish`, {
      token: adminToken,
      body: { longitude: CENTER.lng, latitude: CENTER.lat },
    })

    const fault = await api('POST', '/fault-reports', {
      token: adminToken,
      body: {
        vehicleId: vehicle2.id,
        faultType: 'BRAKE',
        description: '安全测试：管理员故障上报',
        longitude: CENTER.lng,
        latitude: CENTER.lat,
      },
    })
    const studentFaults = await api('GET', '/fault-reports?page=1&size=100', { token: studentToken })
    assert.ok(!studentFaults.list.some((item) => item.id === fault.id))
  })

  await step('disabled account cannot login and responses do not leak passwords', async () => {
    const disabledUsername = `sc_disabled_${runId}`
    const user = await api('POST', '/users', {
      token: adminToken,
      body: {
        username: disabledUsername,
        password: USER_PASSWORD,
        displayName: '停用测试用户',
        roleIds: [roleId],
      },
    })
    assert.ok(!JSON.stringify(user).includes('password'))
    await api('PUT', `/users/${user.id}/status`, {
      token: adminToken,
      body: { status: 0 },
    })
    await api('POST', '/auth/login', {
      body: { username: disabledUsername, password: USER_PASSWORD },
      expectStatus: 403,
      expectCode: 40301,
    })
    const users = await api('GET', `/users?page=1&size=20&keyword=${disabledUsername}`, { token: adminToken })
    assert.ok(!JSON.stringify(users).includes('password'))
    assert.ok(!JSON.stringify(users).includes(USER_PASSWORD))
    const loginResponse = await rawApi('POST', '/auth/login', {
      body: { username: ADMIN_USERNAME, password: ADMIN_PASSWORD },
    })
    assert.ok(!loginResponse.text.includes(ADMIN_PASSWORD))
    assert.ok(!loginResponse.text.includes('"password"'))
  })

  await step('SQL injection payloads are handled safely and JSON input is validated', async () => {
    const users = await api('GET', `/users?page=1&size=20&keyword=${encodeURIComponent("' OR '1'='1")}`, {
      token: adminToken,
    })
    assert.equal(users.total, 0)
    await api('POST', '/auth/login', {
      body: { username: ADMIN_USERNAME },
      expectStatus: 400,
      expectCode: 40001,
    })
    await api('POST', '/auth/login', {
      body: { username: 'x', password: 'y', extra: '<script>alert(1)</script>' },
      expectStatus: 401,
      expectCode: 40101,
    })
  })

  await step('image upload validates auth, type and size', async () => {
    const direct = await rawApi('POST', '/files', { body: new FormData() })
    assert.equal(direct.status, 401)
    assert.equal(direct.payload?.code, 40101)

    const textForm = new FormData()
    textForm.append('file', new Blob(['not-an-image'], { type: 'text/plain' }), 'note.txt')
    const textResult = await rawApi('POST', '/files', { token: adminToken, body: textForm })
    assert.equal(textResult.status, 400)
    assert.equal(textResult.payload?.code, 40001)

    const bigForm = new FormData()
    bigForm.append('file', new Blob([new Uint8Array(6 * 1024 * 1024)], { type: 'image/png' }), 'big.png')
    const bigResult = await rawApi('POST', '/files', { token: adminToken, body: bigForm })
    assert.equal(bigResult.status, 400, `unexpected large upload status ${bigResult.status}: ${bigResult.text.slice(0, 200)}`)
    assert.equal(bigResult.payload?.code, 40001, bigResult.text.slice(0, 200))

    const okForm = new FormData()
    const pngHeader = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])
    okForm.append('file', new Blob([pngHeader, 'security-image-body'], { type: 'image/png' }), 'ok.png')
    const okResult = await rawApi('POST', '/files', { token: adminToken, body: okForm })
    assert.equal(okResult.status, 200)
    const fileId = okResult.payload?.data?.id
    assert.ok(fileId)
    const anonymousDownload = await rawApi('GET', `/files/${fileId}`)
    assert.equal(anonymousDownload.status, 401)
    assert.equal(anonymousDownload.payload?.code, 40101)
  })

  console.log(`\nSecurity workflow finished: ${results.length} steps passed`)
  console.log(`runId=${runId}, adminId=${adminId}, studentId=${studentId}`)
}

main().catch(() => {
  console.error(`\nSecurity workflow FAILED after ${results.length} step(s)`)
  process.exit(1)
})
