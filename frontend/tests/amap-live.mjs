// Real AMap SDK, real map network and real backend map configuration. Business
// API fixtures isolate this check from account creation and database writes.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { spawn, execFile } from 'node:child_process'
import { promisify } from 'node:util'
import { fileURLToPath } from 'node:url'
import { mkdir, writeFile } from 'node:fs/promises'
import path from 'node:path'
import net from 'node:net'

const require = createRequire(import.meta.url)
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const frontend = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const root = path.dirname(frontend)
const backend = path.join(root, 'backend')
const output = path.join(root, 'verification', 'amap')
const execFileAsync = promisify(execFile)
const children = []
const secrets = []
const logs = { backend: '', frontend: '' }
const redact = value => secrets.reduce((text, secret) => text.split(secret).join('[redacted]'), String(value))
const localTime = (value = Date.now()) => new Date(new Date(value).getTime() + 8 * 3600000).toISOString().replace('Z', '+08:00')
const report = { checkedAt: localTime(), sdk: 'real online AMap JS API 2.0', businessData: 'isolated API fixtures; no database writes', routes: [], screenshots: [], liveResponses: 0, authErrors: [], pageErrors: [] }
let browser, activePage, status = 0

async function freePort() {
  const server = net.createServer()
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  const port = server.address().port
  await new Promise(resolve => server.close(resolve))
  return port
}

function launch(command, args, cwd, env, name) {
  const child = spawn(command, args, { cwd, env, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] })
  children.push(child)
  child.stdout.on('data', chunk => { logs[name] += chunk })
  child.stderr.on('data', chunk => { logs[name] += chunk })
  child.on('error', () => {})
  return child
}

async function ready(url, child) {
  const deadline = Date.now() + 25000
  while (Date.now() < deadline) {
    assert.equal(child.exitCode, null, 'A verification server exited before it was ready')
    try { if ((await fetch(url, { signal: AbortSignal.timeout(1000) })).status < 500) return } catch {}
    await new Promise(resolve => setTimeout(resolve, 150))
  }
  throw new Error('Verification service readiness timed out')
}

function instrumentRealMap() {
  const probe = window.__liveMapProbe = { maps: [], markers: [], sdkLoaded: false }
  const append = Node.prototype.appendChild
  function installProbe() {
    if (!probe.sdkLoaded && window.AMap?.Map) {
      probe.sdkLoaded = true
      const OriginalMap = window.AMap.Map
      window.AMap.Map = new Proxy(OriginalMap, { construct(target, options) {
        const map = Reflect.construct(target, options)
        const item = { map, id: typeof options[0] === 'string' ? options[0] : options[0]?.id, alive: true, completed: false }
        probe.maps.push(item)
        map.on('complete', () => { item.completed = true })
        const destroy = map.destroy.bind(map)
        map.destroy = (...values) => { item.alive = false; return destroy(...values) }
        return map
      } })
      const OriginalMarker = window.AMap.Marker
      window.AMap.Marker = new Proxy(OriginalMarker, { construct(target, options) {
        const snapshot = { ...options[0], position: [...(options[0]?.position || [])] }
        const marker = Reflect.construct(target, options)
        probe.markers.push({ marker, options: snapshot })
        return marker
      } })
    }
  }
  Node.prototype.appendChild = function(element) {
    if (this.nodeName === 'HEAD' && element.tagName === 'SCRIPT' && element.src) {
      const url = new URL(element.src, location.href)
      if (url.hostname === 'webapi.amap.com' && url.pathname === '/maps') {
        const callback = url.searchParams.get('callback')
        const original = window[callback]
        window[callback] = (...args) => {
          installProbe()
          return original?.(...args)
        }
        const originalLoad = element.onload
        element.onload = (...args) => { installProbe(); return originalLoad?.(...args) }
      }
    }
    return append.call(this, element)
  }
}

const vehicleRows = [
  { id: 1, vehicleNumber: 'MAP-EV-01', parkingLotId: 1, status: 'IN_USE', batteryLevel: 15, latitude: 30.2153, longitude: 103.8720 },
  { id: 2, vehicleNumber: 'NO-GPS', parkingLotId: 1, status: 'IN_USE', batteryLevel: 85, latitude: null, longitude: null }
]
const lotRows = [
  { id: 1, name: '教学区停车点', location: '教学楼A栋门口', totalSpaces: 30, occupiedSpaces: 2, latitude: 30.2156, longitude: 103.8714 },
  { id: 2, name: '宿舍区停车点', location: '学生宿舍1栋楼下', totalSpaces: 50, occupiedSpaces: 0, latitude: 30.2134, longitude: 103.8742 }
]

async function contextFor(role, origin, failOnce = false) {
  const context = await browser.newContext({ viewport: { width: 1600, height: 1000 }, timezoneId: 'Asia/Shanghai' })
  const identity = { id: role === 'admin' ? 1 : 2, username: 'map-' + role, name: role === 'admin' ? '地图验证管理员' : '地图验证使用者', role }
  await context.addInitScript(user => { localStorage.setItem('token', 'isolated-map-session'); localStorage.setItem('user', JSON.stringify(user)) }, identity)
  await context.addInitScript(instrumentRealMap)
  await context.route(`${origin}/api/**`, route => {
    const key = new URL(route.request().url()).pathname.replace('/api', '')
    const data = {
      '/auth/me': identity, '/vehicles': vehicleRows, '/vehicles/status/IN_USE': vehicleRows,
      '/parking-lots': lotRows, '/stations': [], '/work-orders': [],
      '/dashboard/stats': { totalVehicles: 2, onlineVehicles: 2, activeWorkOrders: 0, pendingWorkOrders: 0, lowBatteryVehicles: 1, violationCount: 0, accidentCount: 0, completedWorkOrdersToday: 0, totalBatterySwaps: 0, vehiclesByStatus: { '在用': 2 }, vehiclesByArea: { '教学区': 2 }, workOrdersByType: {}, violationsByType: {} }
    }[key]
    return route.fulfill({ status: data === undefined ? 404 : 200, contentType: 'application/json', body: JSON.stringify({ success: data !== undefined, message: data === undefined ? 'Unexpected fixture request' : '操作成功', data }) })
  })
  if (failOnce) {
    let blocked = false
    await context.route('https://webapi.amap.com/maps?*', route => {
      if (!blocked) { blocked = true; return route.abort('failed') }
      return route.continue()
    })
  }
  const page = await context.newPage()
  page.on('pageerror', error => report.pageErrors.push(redact(error.stack || error.message)))
  page.on('console', message => {
    for (const code of ['INVALID_USER_KEY', 'INVALID_USER_SCODE', 'USERKEY_PLAT_NOMATCH', 'USERKEY_RECYCLED', 'INVALID_USER_DOMAIN', 'USERKEY_EXPIRED']) {
      if (message.text().includes(code) && !report.authErrors.includes(code)) report.authErrors.push(code)
    }
  })
  page.on('response', response => { if (new URL(response.url()).hostname.endsWith('amap.com') && response.status() === 200) report.liveResponses++ })
  return { context, page }
}

async function verifyRoute(page, origin, route, ids, screenshotName) {
  activePage = page
  await page.goto(origin + route)
  await page.waitForFunction(expected => {
    const active = window.__liveMapProbe?.maps.filter(item => item.alive) || []
    return expected.every(id => active.some(item => item.id === id && item.completed))
  }, ids, { timeout: 30000 })
  await page.locator('.map-status[data-map-state="ready"]').first().waitFor({ state: 'attached', timeout: 30000 })
  assert.equal(await page.locator('.map-status[data-map-state="error"]').count(), 0)
  await page.waitForLoadState('networkidle', { timeout: 15000 })
  await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))))
  for (const id of ids) assert.ok(await page.locator(`#${id} canvas`).count() > 0, 'Real map canvas must exist')
  const coordinates = await page.evaluate(() => window.__liveMapProbe.markers
    .filter(item => item.options.extData?.vehicleNumber || item.options.title?.startsWith('车辆:'))
    .map(item => item.options.position))
  for (const position of coordinates) assert.deepEqual(position, [103.8720, 30.2153], 'Vehicle markers must use the supplied GPS')
  if (route !== '/parking') assert.ok(coordinates.length > 0, 'An actual vehicle marker must render')
  if (route === '/tracking') assert.equal(await page.getByRole('button', { name: '生成调度单', exact: true }).count(), 0)
  const screenshot = path.join(output, screenshotName + '.png')
  await page.screenshot({ path: screenshot, fullPage: true, mask: [page.locator('.user-info, .user-profile, input, textarea')] })
  report.screenshots.push(path.relative(root, screenshot))
  report.routes.push({ route, maps: ids, completed: true, vehicleCoordinatesVerified: coordinates.length > 0 })
}

try {
  await mkdir(output, { recursive: true })
  const apiPort = await freePort(), uiPort = await freePort()
  const apiOrigin = `http://127.0.0.1:${apiPort}`, origin = `http://127.0.0.1:${uiPort}`
  const python = process.env.BACKEND_PYTHON || path.join(backend, '.venv', 'Scripts', 'python.exe')
  const env = { ...process.env }
  delete env.TEST_DATABASE_URL
  const api = launch(python, ['-m', 'uvicorn', 'app:app', '--host', '127.0.0.1', '--port', String(apiPort), '--no-access-log'], backend, env, 'backend')
  await ready(apiOrigin + '/openapi.json', api)
  const config = await (await fetch(apiOrigin + '/map/config')).json()
  if (config.key) secrets.push(config.key)
  assert.equal(config.configured, true, 'A configured AMap JS API key is required for a real network check')
  report.mode = config.mode
  report.securityConfigured = config.securityConfigured
  const ui = launch(process.execPath, ['node_modules/vite/bin/vite.js', '--host', '127.0.0.1', '--port', String(uiPort), '--strictPort'], frontend,
    { ...env, VITE_API_PROXY_TARGET: apiOrigin, VITE_AMAP_KEY: '', VITE_AMAP_SERVICE_HOST: '' }, 'frontend')
  await ready(origin, ui)
  browser = await chromium.launch({ channel: process.env.TEST_BROWSER_CHANNEL || 'chrome', headless: true, args: ['--enable-unsafe-swiftshader'] })
  const user = await contextFor('user', origin)
  await verifyRoute(user.page, origin, '/tracking', ['map'], 'tracking-live')
  await verifyRoute(user.page, origin, '/parking', ['parking-map'], 'parking-live')
  await verifyRoute(user.page, origin, '/user-dashboard', ['user-map', 'vehicle-map'], 'user-live')
  await user.page.getByRole('menuitem').filter({ hasText: '车辆查询' }).click()
  await user.page.locator('.vehicles').waitFor()
  assert.equal(await user.page.evaluate(() => window.__liveMapProbe.maps.filter(item => item.alive).length), 0, 'Leaving the route must destroy real maps')
  await user.context.close()
  const admin = await contextFor('admin', origin)
  await verifyRoute(admin.page, origin, '/', ['dashboard-map'], 'dashboard-live')
  await admin.context.close()
  const retry = await contextFor('user', origin, true)
  activePage = retry.page
  await retry.page.goto(origin + '/tracking')
  await retry.page.getByRole('button', { name: '重试加载地图', exact: true }).waitFor()
  await retry.page.getByRole('button', { name: '重试加载地图', exact: true }).click()
  await retry.page.waitForFunction(() => window.__liveMapProbe.maps.some(item => item.id === 'map' && item.alive && item.completed), null, { timeout: 30000 })
  await retry.page.locator('.map-status[data-map-state="ready"]').waitFor({ state: 'attached', timeout: 30000 })
  assert.equal(await retry.page.evaluate(() => window.__liveMapProbe.maps.filter(item => item.alive).length), 1)
  report.retryVerified = true
  await retry.context.close()
  assert.deepEqual(report.authErrors, [], 'Live AMap authentication must succeed')
  assert.deepEqual(report.pageErrors, [], 'Map pages must not raise uncaught exceptions')
  assert.ok(report.liveResponses > 4, 'Actual map network resources must load')
  report.result = 'passed'
} catch (error) {
  status = 1
  report.result = 'failed'
  report.failure = redact(error.message)
  if (activePage && !activePage.isClosed()) {
    try {
      report.failureProbe = await activePage.evaluate(() => ({
        maps: window.__liveMapProbe?.maps.map(item => ({ id: item.id, alive: item.alive, completed: item.completed })),
        markerCount: window.__liveMapProbe?.markers.length,
        sdkInstrumented: window.__liveMapProbe?.sdkLoaded,
        state: [...document.querySelectorAll('.map-status')].map(element => ({ state: element.dataset.mapState, kind: element.dataset.mapKind, message: element.textContent }))
      }))
    } catch {}
    try { await activePage.screenshot({ path: path.join(output, 'failure.png'), fullPage: true, mask: [activePage.locator('input, textarea, .user-info, .user-profile')] }) } catch {}
  }
} finally {
  await browser?.close()
  for (const child of [...children].reverse()) {
    if (child.exitCode === null && child.pid) {
      try {
        if (process.platform === 'win32') await execFileAsync('taskkill', ['/pid', String(child.pid), '/t', '/f'], { windowsHide: true })
        else child.kill('SIGTERM')
      } catch { child.kill('SIGTERM') }
    }
  }
  await new Promise(resolve => setTimeout(resolve, 100))
  report.childServersStopped = children.every(child => child.exitCode !== null || child.signalCode !== null)
  report.finishedAt = localTime()
  await mkdir(output, { recursive: true })
  await writeFile(path.join(output, 'live-check.json'), JSON.stringify(report, null, 2))
  console.log(JSON.stringify(report, null, 2))
}
process.exitCode = status
