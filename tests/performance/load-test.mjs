#!/usr/bin/env node
/**
 * Stage 8 local API performance baseline.
 * Requires the backend running against the seeded isolated performance database.
 */
import os from 'node:os'

const BASE_URL = process.env.BASE_URL || 'http://localhost:8080/api/v1'
const ADMIN_USERNAME = process.env.ADMIN_USERNAME
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD
const TOTAL_REQUESTS = Number(process.env.TOTAL_REQUESTS || 240)
const CONCURRENCY = Number(process.env.CONCURRENCY || 20)

if (!ADMIN_USERNAME || !ADMIN_PASSWORD) {
  console.error('ADMIN_USERNAME and ADMIN_PASSWORD are required')
  process.exit(1)
}

async function api(method, path, token, body, expectedStatus = 200) {
  const headers = {}
  if (token) headers.Authorization = `Bearer ${token}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  const response = await fetch(`${BASE_URL}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await response.text()
  let payload = null
  try {
    payload = text ? JSON.parse(text) : null
  } catch {
    payload = null
  }
  if (response.status !== expectedStatus || (payload && payload.code !== 0)) {
    throw new Error(`${method} ${path}: ${response.status} ${text.slice(0, 200)}`)
  }
  return payload?.data
}

function percentile(sorted, p) {
  if (sorted.length === 0) return 0
  const index = Math.min(sorted.length - 1, Math.ceil(p * sorted.length) - 1)
  return sorted[Math.max(0, index)]
}

function round(value) {
  return Math.round(value * 100) / 100
}

function summarize(latencies, errors, startedAt, finishedAt) {
  const sorted = [...latencies].sort((a, b) => a - b)
  const sum = sorted.reduce((acc, value) => acc + value, 0)
  const durationSeconds = (finishedAt - startedAt) / 1000
  return {
    requests: latencies.length + errors.length,
    errors: errors.length,
    avgMs: round(sum / Math.max(1, sorted.length)),
    p50Ms: round(percentile(sorted, 0.5)),
    p95Ms: round(percentile(sorted, 0.95)),
    p99Ms: round(percentile(sorted, 0.99)),
    maxMs: round(sorted.length ? sorted[sorted.length - 1] : 0),
    rps: round((latencies.length + errors.length) / Math.max(0.001, durationSeconds)),
    errorSamples: errors.slice(0, 3),
  }
}

async function runLoad(total, concurrency, requestFn) {
  let next = 0
  const latencies = []
  const errors = []
  const startedAt = performance.now()
  async function worker() {
    while (true) {
      const index = next++
      if (index >= total) return
      const t0 = performance.now()
      try {
        await requestFn(index)
        latencies.push(performance.now() - t0)
      } catch (error) {
        errors.push(error instanceof Error ? error.message : String(error))
      }
    }
  }
  await Promise.all(Array.from({ length: concurrency }, () => worker()))
  return summarize(latencies, errors, startedAt, performance.now())
}

function localDate() {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}

async function main() {
  const login = await api('POST', '/auth/login', null, { username: ADMIN_USERNAME, password: ADMIN_PASSWORD })
  const token = login.token
  const today = localDate()
  const vehicles = await api('GET', '/vehicles?page=1&size=1', token)
  const vehicleId = vehicles.list[0]?.id

  const readScenarios = [
    { name: 'GET /vehicles/live (轮询热路径)', path: '/vehicles/live', thresholdMs: 1000 },
    { name: 'GET /areas/map', path: '/areas/map', thresholdMs: 1000 },
    { name: 'GET /vehicles?page=1&size=20', path: '/vehicles?page=1&size=20', thresholdMs: 2000 },
    { name: 'GET /dispatch/inventory', path: '/dispatch/inventory', thresholdMs: 2000 },
    { name: 'GET /dashboard/overview', path: `/dashboard/overview?startDate=${today}&endDate=${today}`, thresholdMs: 3000 },
    { name: 'GET /alerts?page=1&size=20', path: '/alerts?page=1&size=20', thresholdMs: 2000 },
    { name: 'GET /work-orders?page=1&size=20', path: '/work-orders?page=1&size=20', thresholdMs: 2000 },
    { name: 'GET /reservations?page=1&size=20', path: '/reservations?page=1&size=20', thresholdMs: 2000 },
    { name: 'GET /rentals?page=1&size=20', path: '/rentals?page=1&size=20', thresholdMs: 2000 },
  ]

  console.log(
    JSON.stringify(
      {
        environment: {
          node: process.version,
          platform: `${os.platform()} ${os.release()}`,
          cpu: os.cpus()[0]?.model,
          cpuCount: os.cpus().length,
          totalMemGB: round(os.totalmem() / 1024 / 1024 / 1024),
          baseUrl: BASE_URL,
          totalRequestsPerScenario: TOTAL_REQUESTS,
          concurrency: CONCURRENCY,
        },
      },
      null,
      2,
    ),
  )

  let failed = false
  for (const scenario of readScenarios) {
    for (let i = 0; i < 5; i++) {
      await api('GET', scenario.path, token)
    }
    const result = await runLoad(TOTAL_REQUESTS, CONCURRENCY, () => api('GET', scenario.path, token))
    const pass = result.errors === 0 && result.p95Ms <= scenario.thresholdMs
    if (!pass) failed = true
    console.log(
      `READ  ${pass ? 'PASS' : 'FAIL'}  p95=${result.p95Ms}ms  p99=${result.p99Ms}ms  avg=${result.avgMs}ms  rps=${result.rps}  errors=${result.errors}  threshold<=${scenario.thresholdMs}ms  ${scenario.name}`,
    )
    if (result.errors > 0) console.log('  errors:', result.errorSamples.join(' | '))
  }

  const generateLatencies = []
  const rules = { shortageThreshold: 2, surplusThreshold: 3, minBatteryLevel: 30 }
  for (let i = 0; i < 5; i++) {
    const t0 = performance.now()
    const generated = await api('POST', '/dispatch/plans/generate', token, {
      areaIds: undefined,
      ruleOverrides: rules,
    })
    generateLatencies.push(performance.now() - t0)
    if (generated.plan) {
      await api('POST', `/dispatch/plans/${generated.plan.id}/reject`, token, { reason: '性能测试清理' })
    }
  }
  const generateSummary = summarize(generateLatencies, [], 0, 0)
  const generatePass = generateSummary.p95Ms <= 5000
  if (!generatePass) failed = true
  console.log(
    `WRITE ${generatePass ? 'PASS' : 'FAIL'}  p95=${generateSummary.p95Ms}ms  avg=${generateSummary.avgMs}ms  max=${generateSummary.maxMs}ms  threshold<=5000ms  POST /dispatch/plans/generate (5 次顺序)`,
  )

  const statusLatencies = []
  for (let i = 0; i < 20; i++) {
    const t0 = performance.now()
    await api('POST', `/vehicles/${vehicleId}/status`, token, {
      longitude: 99.5,
      latitude: 26.5,
      batteryLevel: 80,
      faultFlag: 0,
      reportedAt: new Date().toISOString().slice(0, 19),
      dataSource: 'MANUAL',
    })
    statusLatencies.push(performance.now() - t0)
  }
  const statusSummary = summarize(statusLatencies, [], 0, 0)
  const statusPass = statusSummary.p95Ms <= 5000
  if (!statusPass) failed = true
  console.log(
    `WRITE ${statusPass ? 'PASS' : 'FAIL'}  p95=${statusSummary.p95Ms}ms  avg=${statusSummary.avgMs}ms  max=${statusSummary.maxMs}ms  threshold<=5000ms  POST /vehicles/{id}/status (20 次顺序)`,
  )

  console.log(`\nPerformance baseline result: ${failed ? 'FAILED' : 'PASSED'}`)
  if (failed) process.exit(1)
}

main().catch((error) => {
  console.error(error instanceof Error ? error.message : error)
  process.exit(1)
})
