// API and SDK are isolated fixtures. This checks the actual Vue retry UI and
// teardown; the root live-SDK harness verifies AMap's real online renderer.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { spawn } from 'node:child_process'
import { createServer } from 'node:net'
import { fileURLToPath } from 'node:url'
import { mkdir } from 'node:fs/promises'
import path from 'node:path'

const require = createRequire(import.meta.url)
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const directory = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const portProbe = createServer()
await new Promise(resolve => portProbe.listen(0, '127.0.0.1', resolve))
const port = portProbe.address().port
await new Promise(resolve => portProbe.close(resolve))
const origin = `http://127.0.0.1:${port}`
const server = spawn(process.execPath, ['node_modules/vite/bin/vite.js', '--host', '127.0.0.1', '--port', String(port), '--strictPort'], {
  cwd: directory, env: { ...process.env, VITE_AMAP_KEY: '', VITE_AMAP_SERVICE_HOST: '' }, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe']
})
let output = '', browser, activePage
server.stdout.on('data', data => { output += data })
server.stderr.on('data', data => { output += data })

function installSDK(options = {}) {
  const probe = window.__retryMapProbe ||= { maps: [], overlays: [], failConstructorId: null, failAttach: 0, holdComplete: false, sdkLoads: 0, resize: new Set(), initTimers: new Set() }
  Object.assign(probe, options)
  probe.sdkLoads++
  if (!probe.instrumented) {
    probe.instrumented = true
    const add = window.addEventListener.bind(window), remove = window.removeEventListener.bind(window)
    window.addEventListener = (event, callback, opts) => { if (event === 'resize') probe.resize.add(callback); return add(event, callback, opts) }
    window.removeEventListener = (event, callback, opts) => { if (event === 'resize') probe.resize.delete(callback); return remove(event, callback, opts) }
    const timeout = window.setTimeout.bind(window), clear = window.clearTimeout.bind(window)
    window.setTimeout = (callback, delay, ...args) => { const id = timeout(callback, delay, ...args); if (delay === 15000) probe.initTimers.add(id); return id }
    window.clearTimeout = id => { probe.initTimers.delete(id); return clear(id) }
  }
  class Overlay {
    constructor(configuration = {}) { this.options = configuration; this.events = new Map(); this.map = null; probe.overlays.push(this) }
    on(event, callback) { if (!this.events.has(event)) this.events.set(event, new Set()); this.events.get(event).add(callback) }
    off(event, callback) { this.events.get(event)?.delete(callback) }
    emit(event, value) { for (const callback of [...this.events.get(event) || []]) callback(value) }
    setMap(map) {
      if (map && probe.failAttach > 0 && this.options.content) { probe.failAttach--; throw new Error('fixture marker attach failure') }
      this.options.content?.remove()
      this.map = map
      if (map && this.options.content) map.element.appendChild(this.options.content)
    }
  }
  class MapStub extends Overlay {
    constructor(id, configuration) {
      super(configuration)
      this.id = id; this.element = document.getElementById(id); this.destroyed = false
      if (probe.failConstructorId === id) {
        probe.failConstructorId = null
        this.element.appendChild(document.createElement('canvas'))
        throw new Error('fixture synchronous constructor failure')
      }
      probe.maps.push(this)
      queueMicrotask(() => { if (!probe.holdComplete && !this.destroyed) this.emit('complete') })
    }
    add(overlay) { overlay.setMap(this) }
    resize() {}
    destroy() { this.destroyed = true; this.element.replaceChildren() }
  }
  window.AMap = { Map: MapStub, Marker: Overlay, Polygon: Overlay, Text: Overlay, Pixel: class {}, LngLat: class {}, GeometryUtil: { isPointInPolygon: () => true } }
}

const vehicles = [{ id: 1, vehicleNumber: 'RETRY-GPS', parkingLotId: 1, status: 'IN_USE', batteryLevel: 15, latitude: 30.2146, longitude: 103.8731 }, { id: 2, vehicleNumber: 'NO-GPS', status: 'IN_USE', batteryLevel: 80, latitude: null, longitude: null }]
const parking = [{ id: 1, name: '测试停车点', location: '教学楼', totalSpaces: 20, occupiedSpaces: 1, latitude: 30.2156, longitude: 103.8714 }]

async function fixture(role, options) {
  const context = await browser.newContext({ viewport: { width: 1700, height: 1100 }, timezoneId: 'Asia/Shanghai' })
  const identity = { id: role === 'admin' ? 1 : 2, username: `map-${role}`, name: '地图测试', role }
  await context.addInitScript(user => { localStorage.setItem('token', 'isolated-retry-token'); localStorage.setItem('user', JSON.stringify(user)) }, identity)
  await context.addInitScript(installSDK, options)
  await context.route(`${origin}/map/config`, route => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ configured: true, key: 'isolated-public-key', serviceHost: '', securityConfigured: false }) }))
  await context.route('https://webapi.amap.com/maps?*', route => {
    const callback = new URL(route.request().url()).searchParams.get('callback')
    return route.fulfill({ status: 200, contentType: 'application/javascript', body: `(${installSDK.toString()})();window[${JSON.stringify(callback)}]?.();` })
  })
  await context.route(`${origin}/api/**`, route => {
    const resource = new URL(route.request().url()).pathname.replace('/api', '')
    const data = {
      '/auth/me': identity, '/vehicles': vehicles, '/vehicles/status/IN_USE': vehicles, '/parking-lots': parking, '/stations': [],
      '/dashboard/stats': { totalVehicles: 2, onlineVehicles: 2, activeWorkOrders: 0, pendingWorkOrders: 0, lowBatteryVehicles: 1, violationCount: 0, accidentCount: 0, completedWorkOrdersToday: 0, totalBatterySwaps: 0, vehiclesByStatus: { 在用: 2 }, vehiclesByArea: { 教学区: 2 }, workOrdersByType: {}, violationsByType: {} }
    }[resource]
    return route.fulfill({ status: data === undefined ? 404 : 200, contentType: 'application/json', body: JSON.stringify({ success: data !== undefined, data, message: data === undefined ? 'Unexpected fixture request' : '操作成功' }) })
  })
  const page = await context.newPage()
  page.setDefaultTimeout(15000)
  const errors = []
  page.on('pageerror', error => errors.push(error.message))
  activePage = page
  return { page, context, errors }
}

async function screenshot(page, name) {
  if (!process.env.MAP_RETRY_ARTIFACT_DIR) return
  await mkdir(process.env.MAP_RETRY_ARTIFACT_DIR, { recursive: true })
  await page.screenshot({ path: path.join(process.env.MAP_RETRY_ARTIFACT_DIR, name + '.png'), fullPage: true, mask: [page.locator('.user-info, .user-profile')] })
}

async function waitState(page, phase) {
  await page.locator(`.map-status[data-map-state="${phase}"]`).first().waitFor({ state: 'attached' })
}
async function recover(page, mapIds) {
  await page.evaluate(() => { window.__retryMapProbe.holdComplete = true })
  await page.getByRole('button', { name: '重试加载地图', exact: true }).first().click()
  await waitState(page, 'loading')
  await page.waitForFunction(ids => {
    const maps = window.__retryMapProbe.maps.filter(map => !map.destroyed)
    return maps.length === ids.length && ids.every(id => maps.some(map => map.id === id))
  }, mapIds)
  await page.evaluate(() => {
    const probe = window.__retryMapProbe
    probe.holdComplete = false
    for (const map of probe.maps.filter(map => !map.destroyed)) map.emit('complete')
  })
  await waitState(page, 'ready')
}
async function assertNoLeaks(page, expectedMaps, resizeBaseline) {
  const state = await page.evaluate(() => {
    const probe = window.__retryMapProbe
    return {
      activeMaps: probe.maps.filter(map => !map.destroyed).length,
      oldListeners: probe.maps.filter(map => map.destroyed).reduce((sum, map) => sum + [...map.events.values()].reduce((n, listeners) => n + listeners.size, 0), 0),
      staleMarkerListeners: probe.overlays.filter(item => item.options.content && !item.map).reduce((sum, item) => sum + [...item.events.values()].reduce((n, listeners) => n + listeners.size, 0), 0),
      initializationTimers: probe.initTimers.size, resize: probe.resize.size
    }
  })
  assert.equal(state.activeMaps, expectedMaps)
  assert.equal(state.oldListeners, 0)
  assert.equal(state.staleMarkerListeners, 0)
  assert.equal(state.initializationTimers, 0)
  if (resizeBaseline !== undefined) assert.equal(state.resize, resizeBaseline)
  return state.resize
}

try {
  const deadline = Date.now() + 25000
  while (true) {
    assert.equal(server.exitCode, null, 'Vite exited before readiness')
    try { if ((await fetch(origin)).ok) break } catch {}
    assert.ok(Date.now() < deadline, 'Vite readiness timed out')
    await new Promise(resolve => setTimeout(resolve, 100))
  }
  browser = await chromium.launch({ headless: true, ...(process.env.BROWSER_EXECUTABLE ? { executablePath: process.env.BROWSER_EXECUTABLE } : { channel: 'chrome' }) })
  const cases = [
    { role: 'admin', route: '/', panel: 'dashboard', maps: ['dashboard-map'], fail: 'dashboard-map' },
    { role: 'user', route: '/tracking', panel: 'tracking', maps: ['map'], fail: 'map' },
    { role: 'user', route: '/user-dashboard', panel: 'user', maps: ['user-map', 'vehicle-map'], fail: 'vehicle-map' },
    { role: 'user', route: '/parking', panel: 'parking', maps: ['parking-map'], fail: 'parking-map' }
  ]
  for (const entry of cases) {
    const { page, context, errors } = await fixture(entry.role, { failConstructorId: entry.fail })
    await page.goto(origin + entry.route)
    await waitState(page, 'error')
    assert.equal(await page.locator('.map-status[data-map-kind="render"]').count() > 0, true)
    await page.getByText('地图显示失败，请重试加载地图；列表数据仍可正常查看。', { exact: true }).first().waitFor()
    await screenshot(page, entry.panel + '-constructor-failure')
    await recover(page, entry.maps)
    const resizeBaseline = await assertNoLeaks(page, entry.maps.length)
    // Rendering failures and later SDK auth failures must each be recoverable.
    await page.evaluate(() => {
      window.__retryMapProbe.failAttach = 1
      window.dispatchEvent(new Event('resize'))
    })
    // The refresh action creates new marker objects, exposing attach failures.
    const refresh = page.getByRole('button', { name: entry.route === '/tracking' ? '刷新位置' : entry.route === '/parking' ? '刷新' : '刷新数据', exact: true })
    await refresh.click()
    await waitState(page, 'error')
    await recover(page, entry.maps)
    await assertNoLeaks(page, entry.maps.length, resizeBaseline)
    await page.evaluate(() => window.__retryMapProbe.maps.find(map => !map.destroyed).emit('error', { info: 'INVALID_USER_KEY' }))
    await waitState(page, 'error')
    assert.equal(await page.locator('.map-status[data-map-kind="configuration"]').count() > 0, true)
    await recover(page, entry.maps)
    await assertNoLeaks(page, entry.maps.length, resizeBaseline)
    await screenshot(page, entry.panel + '-retry-ready')
    if (entry.role === 'user') {
      assert.equal(await page.getByRole('button', { name: '生成调度单', exact: true }).count(), 0)
      assert.equal(await page.getByRole('button', { name: '点击地图添加', exact: true }).count(), 0)
    }
    await page.locator('.el-menu-item').filter({ hasText: entry.role === 'admin' ? '车辆管理' : '车辆查询' }).click()
    await page.locator('.vehicles').waitFor()
    await assertNoLeaks(page, 0)
    assert.deepEqual(errors, [])
    await context.close()
  }
  console.log('Map retry browser checks passed for all four real Vue views: constructor/render/auth errors, loading and retry UI, two-map readiness, repeated cleanup, no pageerror, and user read-only controls. API and AMap are isolated fixtures.')
} catch (error) {
  if (activePage && !activePage.isClosed()) { try { await screenshot(activePage, 'failure') } catch {} }
  console.error(error.stack || error.message)
  console.error(output.slice(-2000))
  process.exitCode = 1
} finally {
  await browser?.close()
  server.kill()
}
