// This check uses an isolated API and map SDK stub. It does not validate AMap's live service.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { spawn } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

const require = createRequire(import.meta.url)
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const directory = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const port = Number(process.env.FRONTEND_TEST_PORT || 5291)
const origin = `http://127.0.0.1:${port}`
const server = spawn(process.execPath, ['node_modules/vite/bin/vite.js', '--host', '127.0.0.1', '--port', String(port), '--strictPort'], { cwd: directory, env: { ...process.env, VITE_AMAP_KEY: '', VITE_AMAP_SERVICE_HOST: '' }, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] })
let serverOutput = ''
server.stdout.on('data', data => { serverOutput += data })
server.stderr.on('data', data => { serverOutput += data })
let browser
let activePage

const attack = '<img src=x onerror="window.__injected=true">'
const vehicles = [{ id: 1, vehicleNumber: attack, parkingLotId: 1, status: 'IN_USE', batteryLevel: 10, latitude: 30.2146, longitude: 103.8731 }, { id: 2, vehicleNumber: 'NO-GPS', parkingLotId: 1, status: 'IN_USE', batteryLevel: 80, latitude: null, longitude: null }, { id: 3, vehicleNumber: 'BAD-GPS', status: 'IN_USE', batteryLevel: 70, latitude: 999, longitude: 103 }]
const parkingLots = [{ id: 1, name: attack, location: '教学楼', totalSpaces: 20, occupiedSpaces: 2, latitude: 30.2156, longitude: 103.8714 }, { id: 2, name: 'NO-GPS-LOT', totalSpaces: 10, occupiedSpaces: 0, latitude: null, longitude: null }]
const stations = [{ id: 1, stationName: attack, latitude: 30.218, longitude: 103.871 }]

function installMapStub() {
  window.__injected = false
  const probe = window.__mapProbe = { maps: [], markers: [], resizeListeners: new Set() }
  const addEvent = window.addEventListener.bind(window), removeEvent = window.removeEventListener.bind(window)
  window.addEventListener = (event, listener, options) => { if (event === 'resize') probe.resizeListeners.add(listener); return addEvent(event, listener, options) }
  window.removeEventListener = (event, listener, options) => { if (event === 'resize') probe.resizeListeners.delete(listener); return removeEvent(event, listener, options) }
  class EventObject {
    constructor(options = {}) { this.options = options; this.events = new Map() }
    on(event, callback) { if (!this.events.has(event)) this.events.set(event, new Set()); this.events.get(event).add(callback) }
    off(event, callback) { this.events.get(event)?.delete(callback) }
    emit(event, value) { for (const callback of this.events.get(event) || []) callback(value) }
    setMap(map) { this.options.content?.remove(); this.map = map; if (map && this.options.content) map.element.appendChild(this.options.content) }
  }
  class MapStub extends EventObject {
    constructor(id, options) { super(options); this.element = document.getElementById(id); this.id = id; this.destroyed = false; probe.maps.push(this); setTimeout(() => this.emit('complete'), 0) }
    add(overlay) { overlay.setMap(this) }
    resize() {}
    destroy() { this.destroyed = true; this.element.replaceChildren(); this.events.clear() }
  }
  class MarkerStub extends EventObject {
    constructor(options) { super(options); if (!(options.content instanceof HTMLElement)) throw new Error('Marker content must be a DOM node'); probe.markers.push(this) }
  }
  window.AMap = { Map: MapStub, Marker: MarkerStub, Polygon: EventObject, Text: EventObject, Pixel: class {}, LngLat: class {}, GeometryUtil: { isPointInPolygon: () => true } }
}

async function createPage(role, withMap = true) {
  const context = await browser.newContext({ viewport: { width: 1700, height: 1000 }, timezoneId: 'Asia/Shanghai' })
  const user = { id: role === 'admin' ? 1 : 2, username: role, name: role === 'admin' ? '管理员' : '使用者', role }
  await context.addInitScript(({ user }) => { localStorage.setItem('token', `${user.role}-test-token`); localStorage.setItem('user', JSON.stringify(user)) }, { user })
  if (withMap === true) await context.addInitScript(installMapStub)
  const mapRequests = []
  await context.route(`${origin}/map/config`, route => {
    mapRequests.push('/map/config')
    return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ configured: withMap === 'config', key: withMap === 'config' ? 'isolated-test-public-key' : '', serviceHost: withMap === 'config' ? '/_AMapService' : '', securityConfigured: withMap === 'config' }) })
  })
  await context.route('**/webapi.amap.com/**', route => {
    if (withMap !== 'config') return route.fulfill({ status: 200, contentType: 'application/javascript', body: '' })
    const url = new URL(route.request().url())
    assert.equal(url.searchParams.get('plugin'), 'AMap.GeometryUtil')
    const callback = url.searchParams.get('callback')
    const body = `(${installMapStub.toString()})(); if (typeof window[${JSON.stringify(callback)}] === 'function') window[${JSON.stringify(callback)}]();`
    return route.fulfill({ status: 200, contentType: 'application/javascript', body })
  })
  const requests = []
  await context.route(`${origin}/api/**`, route => {
    const url = new URL(route.request().url()), key = url.pathname.replace('/api', '')
    requests.push(key)
    const data = { '/auth/me': user, '/vehicles': vehicles, '/vehicles/status/IN_USE': vehicles, '/parking-lots': parkingLots, '/stations': stations, '/work-orders': [], '/dashboard/stats': { totalVehicles: 3, onlineVehicles: 3, activeWorkOrders: 0, pendingWorkOrders: 0, violationCount: 0, accidentCount: 0, vehiclesByStatus: { '在用': 3 }, vehiclesByArea: { '教学楼': 3 }, workOrdersByType: { '换电': 0 }, violationsByType: { '违规停车': 0 } } }[key]
    return route.fulfill({ status: data === undefined ? 404 : 200, contentType: 'application/json', body: JSON.stringify({ success: data !== undefined, message: data === undefined ? 'Unexpected API request' : '操作成功', data, timestamp: new Date().toISOString() }) })
  })
  const page = await context.newPage()
  activePage = page
  const errors = []
  page.on('pageerror', error => errors.push(error.message))
  page.on('console', message => { if (message.type() === 'error') console.error('Browser console:', message.text()) })
  return { context, page, requests, mapRequests, errors }
}

try {
  let ready = false
  for (let index = 0; index < 100; index++) {
    try { if ((await fetch(origin)).ok) { ready = true; break } } catch {}
    await new Promise(resolve => setTimeout(resolve, 100))
  }
  assert.ok(ready, serverOutput)
  browser = await chromium.launch({ channel: process.env.TEST_BROWSER_CHANNEL || 'chrome', headless: true })
  const user = await createPage('user')
  await user.page.goto(`${origin}/tracking`)
  await user.page.locator('.tracking').waitFor()
  await user.page.waitForFunction(() => window.__mapProbe.markers.some(marker => marker.map))
  assert.equal(await user.page.getByText('生成调度单', { exact: true }).count(), 0)
  assert.equal(await user.page.locator('.el-menu-item').filter({ hasText: '工单' }).count(), 0)
  assert.ok(!user.requests.includes('/geofences') && !user.requests.includes('/stations'))
  assert.equal(await user.page.locator('#map .vehicle-name').textContent(), attack)
  assert.equal(await user.page.locator('#map img').count(), 0)
  assert.equal(await user.page.evaluate(() => window.__injected), false)
  const actualPosition = await user.page.evaluate(() => window.__mapProbe.markers.find(marker => marker.map && marker.options.extData?.vehicleNumber).options.position)
  assert.deepEqual(actualPosition, [103.8731, 30.2146])

  await user.page.locator('.el-menu-item').filter({ hasText: '停车点查询' }).click()
  await user.page.locator('.parking').waitFor()
  await user.page.waitForFunction(() => window.__mapProbe.maps.some(map => map.id === 'parking-map' && !map.destroyed))
  assert.equal(await user.page.getByText('点击地图添加', { exact: true }).count(), 0)
  assert.equal(await user.page.getByRole('button', { name: '编辑', exact: true }).count(), 0)
  await user.page.locator('#parking-map .parking-marker').click()
  assert.equal(await user.page.locator('.el-dialog:visible').count(), 0)
  assert.equal(await user.page.locator('#parking-map img').count(), 0)
  let vehiclePageResizeBaseline
  for (let index = 0; index < 3; index++) {
    await user.page.locator('.el-menu-item').filter({ hasText: '实时定位' }).click()
    await user.page.locator('.tracking').waitFor()
    await user.page.locator('.el-menu-item').filter({ hasText: '车辆查询' }).click()
    await user.page.locator('.vehicles').waitFor()
    const maps = await user.page.evaluate(() => window.__mapProbe.maps.filter(map => !map.destroyed).length)
    assert.equal(maps, 0)
    const resizeCount = await user.page.evaluate(() => window.__mapProbe.resizeListeners.size)
    if (index === 0) vehiclePageResizeBaseline = resizeCount
    else assert.equal(resizeCount, vehiclePageResizeBaseline)
  }
  await user.page.goto(`${origin}/workorders`)
  await user.page.waitForURL('**/user-dashboard')
  assert.ok(!user.requests.includes('/work-orders'))
  await user.page.waitForFunction(() => window.__mapProbe.markers.some(marker => marker.map))
  assert.equal(await user.page.locator('#vehicle-map .vehicle-marker-amap').count(), 1)
  assert.equal(await user.page.locator('#user-map img').count(), 0)
  assert.deepEqual(user.errors, [])
  await user.context.close()

  const admin = await createPage('admin')
  await admin.page.goto(origin)
  await admin.page.locator('.dashboard').waitFor()
  await admin.page.waitForFunction(() => window.__mapProbe.markers.some(marker => marker.options.extData?.vehicleNumber))
  assert.equal(await admin.page.locator('#dashboard-map .vehicle-marker-dashboard').count(), 1)
  assert.deepEqual(await admin.page.evaluate(() => window.__mapProbe.markers.find(marker => marker.options.extData?.vehicleNumber).options.position), [103.8731, 30.2146])
  assert.equal(await admin.page.locator('#dashboard-map img').count(), 0)
  await admin.page.locator('canvas').first().waitFor()
  await admin.page.locator('.el-menu-item').filter({ hasText: '车辆管理' }).click()
  await admin.page.locator('.vehicles').waitFor()
  assert.equal(await admin.page.locator('canvas').count(), 0)
  assert.equal(await admin.page.evaluate(() => window.__mapProbe.maps.filter(map => !map.destroyed).length), 0)
  assert.deepEqual(admin.errors, [])
  await admin.context.close()
  const noMap = await createPage('user', false)
  await noMap.page.goto(`${origin}/user-dashboard`)
  await noMap.page.getByText('地图未配置；车辆和停车点列表仍可正常使用', { exact: true }).first().waitFor()
  await noMap.page.getByText('NO-GPS', { exact: true }).waitFor()
  assert.deepEqual(noMap.errors, [])
  assert.equal(noMap.mapRequests.length, 1)
  await noMap.context.close()
  const configured = await createPage('user', 'config')
  await configured.page.goto(`${origin}/tracking`)
  await configured.page.locator('.tracking').waitFor()
  await configured.page.waitForFunction(() => window.__mapProbe?.markers.some(marker => marker.map))
  assert.equal(configured.mapRequests.length, 1)
  assert.equal(await configured.page.evaluate(() => window._AMapSecurityConfig.serviceHost), `${origin}/_AMapService`)
  assert.equal(await configured.page.evaluate(() => 'securityJsCode' in window._AMapSecurityConfig), false)
  assert.deepEqual(configured.errors, [])
  await configured.context.close()
  console.log('Browser checks passed: role restrictions, isolated Tracking loads, safe DOM markers, real coordinates, missing-location filtering, map/chart teardown. API and AMap are isolated stubs.')
} catch (error) {
  if (activePage && !activePage.isClosed()) console.error('Browser failure context:', activePage.url(), (await activePage.locator('body').innerText()).slice(0, 2500))
  console.error(serverOutput.slice(-2500))
  throw error
} finally {
  await browser?.close()
  server.kill()
}
