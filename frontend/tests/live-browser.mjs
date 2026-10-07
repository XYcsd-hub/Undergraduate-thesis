// Real login, real UI actions and real backend requests against a disposable
// local service. Only AMap is stubbed; API responses are never intercepted.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
import { randomUUID } from 'node:crypto'
import { mkdir } from 'node:fs/promises'
import path from 'node:path'
import { parkingPayload, vehiclePayload } from '../src/utils/forms.js'

const require = createRequire(import.meta.url)
const credentials = {
  adminUsername: process.env.LIVE_ADMIN_USERNAME, adminPassword: process.env.LIVE_ADMIN_PASSWORD,
  userUsername: process.env.LIVE_USER_USERNAME, userPassword: process.env.LIVE_USER_PASSWORD
}
const secrets = Object.values(credentials).filter(Boolean)
const redact = value => secrets.reduce((text, secret) => text.split(secret).join('[redacted]'), String(value))
const prefix = `UI-${randomUUID().slice(0, 8)}`
const created = []
const pageErrors = []
const consoleErrors = []
const cleanupErrors = []
const previousSelectDropdown = new WeakMap()
let browser, admin, user, origin, activePage, primaryError, screenshotCount = 0

function installMapStub() {
  class Overlay {
    constructor(options = {}) { this.options = options; this.events = new Map() }
    on(event, listener) { if (!this.events.has(event)) this.events.set(event, new Set()); this.events.get(event).add(listener) }
    off(event, listener) { this.events.get(event)?.delete(listener) }
    emit(event, value) { for (const listener of this.events.get(event) || []) listener(value) }
    setMap(map) { this.options.content?.remove(); this.map = map; if (map && this.options.content) map.element.appendChild(this.options.content) }
  }
  class MapStub extends Overlay {
    constructor(id, options) { super(options); this.element = document.getElementById(id); queueMicrotask(() => this.emit('complete')) }
    add(overlay) { overlay.setMap(this) }
    resize() {}
    destroy() { this.element?.replaceChildren(); this.events.clear() }
  }
  window.AMap = {
    Map: MapStub, Marker: Overlay, Polygon: Overlay, Text: Overlay,
    Pixel: class {}, LngLat: class {}, GeometryUtil: { isPointInPolygon: () => true }
  }
}

function escaped(value) { return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') }
function visibleDialog(page, title) {
  return page.locator('.el-dialog:visible').filter({ has: page.locator('.el-dialog__title').filter({ hasText: new RegExp(`^${escaped(title)}$`) }) })
}
function formItem(page, dialog, label) {
  return dialog.locator('.el-form-item').filter({ has: page.locator('.el-form-item__label').filter({ hasText: new RegExp(`^${escaped(label)}:?$`) }) })
}
async function fill(page, dialog, label, value) {
  const item = formItem(page, dialog, label)
  const input = item.locator('input, textarea').first()
  await input.fill(String(value))
  if (await item.locator('.el-date-editor').count()) await input.press('Enter')
  await input.press('Tab')
}
async function choose(page, dialog, label, text) {
  // Element Plus keeps each select's teleported dropdown in the DOM while its
  // exit animation runs. Bind to this combobox's own listbox ID, rather than
  // querying whichever global dropdown is still momentarily visible.
  await previousSelectDropdown.get(page)?.waitFor({ state: 'hidden' })
  const select = formItem(page, dialog, label).locator('.el-select')
  const combobox = select.locator('[role="combobox"]')
  await combobox.waitFor({ state: 'attached' })
  const menuId = await combobox.getAttribute('aria-controls') || await combobox.getAttribute('aria-owns')
  assert.ok(menuId, `Select for ${label} must identify its listbox`)
  const dropdown = page.locator(`[id=${JSON.stringify(menuId)}]`)
  if (await combobox.getAttribute('aria-expanded') !== 'true') await select.click()
  await select.locator('[role="combobox"][aria-expanded="true"]').waitFor({ state: 'attached' })
  await dropdown.waitFor({ state: 'visible' })
  const option = dropdown.getByText(text, { exact: true })
  await option.waitFor({ state: 'visible' })
  assert.equal(await option.count(), 1, `Expected a unique option for ${label}`)
  await option.click()
  await select.locator('[role="combobox"][aria-expanded="false"]').waitFor({ state: 'attached' })
  await dropdown.waitFor({ state: 'hidden' })
  previousSelectDropdown.set(page, dropdown)
}
function responseFor(page, method, pathname) {
  return page.waitForResponse(response => new URL(response.url()).pathname === pathname && response.request().method() === method)
}
async function mutate(page, method, pathname, action) {
  const pending = responseFor(page, method, pathname)
  await action()
  const response = await pending
  const body = await response.json()
  assert.equal(response.status(), 200, `${method} ${pathname}: ${redact(body.message || 'HTTP operation failed')}`)
  assert.equal(body.success, true, `${method} ${pathname}: ${redact(body.message || 'API operation failed')}`)
  return { row: body.data, payload: response.request().postDataJSON() }
}
async function navigate(session, pathname, selector, resources) {
  activePage = session.page
  const loaded = resources.map(resource => responseFor(session.page, 'GET', `/api/${resource}`))
  await session.page.goto(new URL(pathname, origin).href)
  await Promise.all(loaded)
  await session.page.locator(selector).waitFor({ state: 'visible' })
}
function tableRow(page, value) {
  return page.locator('.el-table__body-wrapper tr').filter({ hasText: value })
}
async function api(session, method, resource, payload) {
  const response = await session.context.request.fetch(new URL(`/api/${resource}`, origin).href, {
    method, headers: { Authorization: `Bearer ${session.token}` },
    ...(payload === undefined ? {} : { data: payload }), timeout: 10000
  })
  const body = await response.json()
  assert.equal(response.status(), 200, `${method} ${resource}: ${redact(body.message || 'HTTP operation failed')}`)
  assert.equal(body.success, true, `${method} ${resource}: ${redact(body.message || 'API operation failed')}`)
  return body.data
}
function remember(resource, row) { created.push({ resource, id: row.id }); return row }

async function finishWorkOrderThroughUI(session, order, person, evaluation) {
  const page = session.page
  await tableRow(page, order.orderNumber).getByRole('button', { name: '派单', exact: true }).click()
  let dialog = visibleDialog(page, '分配运维人员')
  await choose(page, dialog, '运维人员', person.name)
  const assigned = await mutate(page, 'POST', `/api/work-orders/${order.id}/assign`, () => dialog.getByRole('button', { name: '确认分配', exact: true }).click())
  assert.equal(assigned.row.personnelId, person.id)
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(page, order.orderNumber).getByText('已派单', { exact: true }).waitFor()
  await mutate(page, 'POST', `/api/work-orders/${order.id}/accept`, () => tableRow(page, order.orderNumber).getByRole('button', { name: '接单', exact: true }).click())
  await tableRow(page, order.orderNumber).getByText('已接单', { exact: true }).waitFor()
  await mutate(page, 'POST', `/api/work-orders/${order.id}/start`, () => tableRow(page, order.orderNumber).getByRole('button', { name: '开始', exact: true }).click())
  await tableRow(page, order.orderNumber).getByText('执行中', { exact: true }).waitFor()
  await tableRow(page, order.orderNumber).getByRole('button', { name: '完成', exact: true }).click()
  dialog = visibleDialog(page, '完成工单')
  await fill(page, dialog, '评价', evaluation)
  const completed = await mutate(page, 'POST', `/api/work-orders/${order.id}/complete`, () => dialog.getByRole('button', { name: '确认完成', exact: true }).click())
  assert.equal(completed.row.status, 'COMPLETED')
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(page, order.orderNumber).getByText('已完成', { exact: true }).waitFor()
}

async function screenshot(page, name) {
  if (!process.env.LIVE_ARTIFACT_DIR || await page.locator('.login-container').isVisible()) return
  const directory = path.resolve(process.env.LIVE_ARTIFACT_DIR)
  const relative = path.relative(path.resolve('D:/Data/.temp'), directory)
  assert.ok(!relative.startsWith('..') && !path.isAbsolute(relative), 'Screenshots must use the dedicated temporary root')
  await mkdir(directory, { recursive: true })
  await page.screenshot({
    path: path.join(directory, `${name}.png`), fullPage: true,
    mask: [page.locator('input, textarea, .user-info, .user-profile'),
      page.getByText(credentials.adminUsername, { exact: true }), page.getByText(credentials.userUsername, { exact: true })]
  })
  screenshotCount++
}

async function login(username, password, role) {
  const context = await browser.newContext({ viewport: { width: 1700, height: 1100 }, timezoneId: 'Asia/Shanghai' })
  await context.addInitScript(installMapStub)
  await context.route('**/*', route => {
    const url = new URL(route.request().url())
    if (['127.0.0.1', 'localhost', '[::1]'].includes(url.hostname)) return route.continue()
    if (url.hostname === 'webapi.amap.com') return route.fulfill({ status: 200, contentType: 'application/javascript', body: '' })
    return route.abort('blockedbyclient')
  })
  const page = await context.newPage()
  activePage = page
  page.setDefaultTimeout(15000)
  page.on('pageerror', error => pageErrors.push(redact(error.message)))
  page.on('console', message => { if (message.type() === 'error') consoleErrors.push(redact(message.text())) })
  await page.goto(new URL('/login', origin).href)
  const form = page.locator('.login-form:visible')
  await form.getByPlaceholder('请输入用户名', { exact: true }).fill(username)
  await form.getByPlaceholder('请输入密码', { exact: true }).fill(password)
  const { row } = await mutate(page, 'POST', '/api/auth/login', () => form.getByRole('button', { name: /登\s*录/ }).click())
  assert.ok(row.token, 'Real login must return a session token')
  secrets.push(row.token)
  assert.equal(row.user.role, role)
  await page.waitForURL(url => url.pathname === (role === 'admin' ? '/' : '/user-dashboard'))
  return { context, page, token: row.token, identity: row.user }
}

try {
  assert.equal(process.env.LIVE_TEST_DISPOSABLE, '1', 'Use an explicitly disposable test backend')
  const url = new URL(process.env.LIVE_FRONTEND_URL)
  assert.ok(['http:', 'https:'].includes(url.protocol) && ['127.0.0.1', 'localhost', '[::1]'].includes(url.hostname), 'Only a loopback frontend is allowed')
  origin = url.origin
  assert.ok(Object.values(credentials).every(Boolean), 'Provide the four LIVE login credential variables through the child-process environment')
  const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
  browser = await chromium.launch({ headless: true, ...(process.env.BROWSER_EXECUTABLE ? { executablePath: process.env.BROWSER_EXECUTABLE } : { channel: 'chrome' }) })
  admin = await login(credentials.adminUsername, credentials.adminPassword, 'admin')
  user = await login(credentials.userUsername, credentials.userPassword, 'user')

  // API-only fixture setup uses the sessions obtained from real UI login.
  const source = remember('parking-lots', await api(admin, 'POST', 'parking-lots', parkingPayload({ name: `${prefix}-停车点`, location: '教学楼', totalSpaces: 5, description: '独立浏览器测试', latitude: 30.2156, longitude: 103.8714 })))
  const vehicle = remember('vehicles', await api(admin, 'POST', 'vehicles', vehiclePayload({ vehicleNumber: `${prefix}-EV`, parkingLotId: source.id, batteryLevel: 11, latitude: 30.2156, longitude: 103.8714, deploymentTime: '2026-10-07T09:00:00+08:00' })))

  await navigate(user, '/vehicles', '.vehicles', ['vehicles', 'parking-lots'])
  await tableRow(user.page, vehicle.vehicleNumber).waitFor()
  for (const text of ['添加车辆', '编辑', '改状态', '删除']) assert.equal(await user.page.getByRole('button', { name: text, exact: true }).count(), 0, 'Ordinary users must have a read-only vehicle page')
  assert.equal(await user.page.locator('.el-menu-item').filter({ hasText: '工单' }).count(), 0)
  await user.page.goto(new URL('/workorders', origin).href)
  await user.page.waitForURL(url => url.pathname === '/user-dashboard')

  await navigate(admin, '/personnel', '.personnel', ['accounts', 'personnel'])
  await admin.page.getByRole('button', { name: '添加人员', exact: true }).click()
  let dialog = visibleDialog(admin.page, '添加人员')
  await choose(admin.page, dialog, '姓名', user.identity.name)
  await fill(admin.page, dialog, '入职日期', '2026-10-07')
  const person = remember('personnel', (await mutate(admin.page, 'POST', '/api/personnel', () => dialog.getByRole('button', { name: '保存', exact: true }).click())).row)
  assert.equal(person.joinDate, '2026-10-07')
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(admin.page, person.employeeNumber).getByRole('button', { name: '编辑', exact: true }).click()
  dialog = visibleDialog(admin.page, '编辑人员')
  await fill(admin.page, dialog, '入职日期', '2026-10-08')
  const changedPerson = await mutate(admin.page, 'PUT', `/api/personnel/${person.id}`, () => dialog.getByRole('button', { name: '保存', exact: true }).click())
  assert.equal(changedPerson.row.joinDate, '2026-10-08')
  await dialog.waitFor({ state: 'hidden' })

  await navigate(admin, '/maintenance', '.maintenance', ['maintenance', 'vehicles'])
  await admin.page.getByRole('button', { name: '添加记录', exact: true }).click()
  dialog = visibleDialog(admin.page, '添加记录')
  await choose(admin.page, dialog, '车辆编号', vehicle.vehicleNumber)
  await fill(admin.page, dialog, '描述', `${prefix}-维保`)
  await fill(admin.page, dialog, '维保日期', '2026-10-07')
  await fill(admin.page, dialog, '下次维保', '2026-11-07')
  const maintenance = remember('maintenance', (await mutate(admin.page, 'POST', '/api/maintenance', () => dialog.getByRole('button', { name: '保存', exact: true }).click())).row)
  assert.equal(maintenance.maintenanceDate, '2026-10-07')
  assert.equal(maintenance.nextMaintenanceDate, '2026-11-07')
  assert.equal(maintenance.vehicleId, vehicle.id)
  await dialog.waitFor({ state: 'hidden' })

  await navigate(user, '/user-incidents', '.user-incidents', ['violations', 'accidents', 'vehicles'])
  await user.page.getByRole('button', { name: '上报违规', exact: true }).click()
  dialog = visibleDialog(user.page, '上报违规')
  await choose(user.page, dialog, '违规类型', '违规停车')
  await choose(user.page, dialog, '车辆', vehicle.vehicleNumber)
  await fill(user.page, dialog, '位置', `${prefix}-违规位置`)
  await fill(user.page, dialog, '描述', `${prefix}-违规事实`)
  await fill(user.page, dialog, '违规时间', '2026-10-07 09:20:00')
  const violationResult = await mutate(user.page, 'POST', '/api/violations', () => dialog.getByRole('button', { name: '上报', exact: true }).click())
  const violation = remember('violations', violationResult.row)
  assert.equal(violation.vehicleId, vehicle.id)
  assert.equal(violation.reporterAccountId, user.identity.id)
  assert.equal(violation.violationTime, '2026-10-07T09:20:00+08:00')
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(user.page, violation.violationNumber).getByText('已检测', { exact: true }).waitFor()
  await user.page.getByRole('tab', { name: '事故记录', exact: true }).click()
  await user.page.getByRole('button', { name: '上报事故', exact: true }).click()
  dialog = visibleDialog(user.page, '上报事故')
  for (const label of ['状态', '原因分析', '责任认定', '预估费用']) assert.equal(await formItem(user.page, dialog, label).count(), 0)
  await choose(user.page, dialog, '车辆编号', vehicle.vehicleNumber)
  await fill(user.page, dialog, '位置', `${prefix}-事故位置`)
  await fill(user.page, dialog, '事故描述', `${prefix}-事故事实`)
  await fill(user.page, dialog, '事故时间', '2026-10-07 09:30:00')
  const incidentResult = await mutate(user.page, 'POST', '/api/accidents', () => dialog.getByRole('button', { name: '上报', exact: true }).click())
  const incident = remember('accidents', incidentResult.row)
  assert.equal(incident.status, 'REPORTED')
  assert.equal(incident.reporterAccountId, user.identity.id)
  assert.equal(incident.accidentTime, '2026-10-07T09:30:00+08:00')
  assert.deepEqual(Object.keys(incidentResult.payload).sort(), ['accidentTime', 'description', 'location', 'type', 'vehicleId'])
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(user.page, incident.accidentNumber).waitFor()

  await navigate(admin, '/incidents', '.incidents', ['violations', 'accidents', 'vehicles'])
  await tableRow(admin.page, violation.violationNumber).getByRole('button', { name: '处理', exact: true }).click()
  dialog = visibleDialog(admin.page, '处理违规')
  await fill(admin.page, dialog, '处理结果', `${prefix}-恢复通道`)
  const handled = await mutate(admin.page, 'POST', `/api/violations/${violation.id}/handle`, () => dialog.getByRole('button', { name: '确认处理', exact: true }).click())
  assert.equal(handled.row.status, 'RESOLVED')
  await dialog.waitFor({ state: 'hidden' })
  await admin.page.getByRole('tab', { name: '事故管理', exact: true }).click()
  await tableRow(admin.page, incident.accidentNumber).getByRole('button', { name: '编辑', exact: true }).click()
  dialog = visibleDialog(admin.page, '编辑事故')
  await choose(admin.page, dialog, '状态', '调查中')
  await fill(admin.page, dialog, '位置', `${prefix}-已核对位置`)
  await fill(admin.page, dialog, '处理结果', `${prefix}-已联系上报人`)
  const changedIncident = await mutate(admin.page, 'PUT', `/api/accidents/${incident.id}`, () => dialog.getByRole('button', { name: '保存', exact: true }).click())
  assert.equal(changedIncident.row.status, 'INVESTIGATING')
  await dialog.waitFor({ state: 'hidden' })
  await admin.page.getByRole('button', { name: '记录事故', exact: true }).click()
  dialog = visibleDialog(admin.page, '记录事故')
  assert.equal(await formItem(admin.page, dialog, '处理结果').count(), 0)
  await choose(admin.page, dialog, '车辆编号', vehicle.vehicleNumber)
  await fill(admin.page, dialog, '位置', `${prefix}-管理员事实位置`)
  await fill(admin.page, dialog, '事故描述', `${prefix}-编辑后新增事实`)
  await fill(admin.page, dialog, '事故时间', '2026-10-07 10:00:00')
  const newIncidentResult = await mutate(admin.page, 'POST', '/api/accidents', () => dialog.getByRole('button', { name: '保存', exact: true }).click())
  const otherIncident = remember('accidents', newIncidentResult.row)
  assert.notEqual(otherIncident.accidentNumber, incident.accidentNumber)
  assert.equal(otherIncident.status, 'REPORTED')
  assert.equal(otherIncident.insuranceProcessed, false)
  assert.deepEqual(Object.keys(newIncidentResult.payload).sort(), ['accidentTime', 'description', 'location', 'type', 'vehicleId'])
  await dialog.waitFor({ state: 'hidden' })

  await navigate(user, '/user-incidents', '.user-incidents', ['violations', 'accidents', 'vehicles'])
  await tableRow(user.page, violation.violationNumber).getByText('已处理', { exact: true }).waitFor()
  await user.page.getByRole('tab', { name: '事故记录', exact: true }).click()
  await tableRow(user.page, incident.accidentNumber).getByText('调查中', { exact: true }).waitFor()
  assert.equal(await tableRow(user.page, otherIncident.accidentNumber).count(), 0, 'My incidents must exclude administrator reports')
  await tableRow(user.page, incident.accidentNumber).getByRole('button', { name: '详情', exact: true }).click()
  dialog = visibleDialog(user.page, '事故详情')
  await dialog.getByText(`${prefix}-已联系上报人`, { exact: true }).waitFor()
  await screenshot(user.page, 'live-user-own-incidents')
  await dialog.locator('.el-dialog__headerbtn').click()
  const ownIncidents = await api(user, 'GET', 'accidents')
  assert.ok(ownIncidents.every(row => row.reporterAccountId === user.identity.id))

  // Exercise the actual vehicle dialog, rather than only its shared helper:
  // editing A leaves non-default battery/GPS values which must not leak into B.
  await navigate(admin, '/vehicles', '.vehicles', ['vehicles', 'parking-lots'])
  await tableRow(admin.page, vehicle.vehicleNumber).getByRole('button', { name: '编辑', exact: true }).click()
  dialog = visibleDialog(admin.page, '编辑车辆')
  await fill(admin.page, dialog, '电量 (%)', '37')
  await fill(admin.page, dialog, '纬度', '30.216123')
  await fill(admin.page, dialog, '经度', '103.872123')
  const editedVehicle = await mutate(admin.page, 'PUT', `/api/vehicles/${vehicle.id}`, () => dialog.getByRole('button', { name: '保存', exact: true }).click())
  assert.equal(editedVehicle.row.batteryLevel, 37)
  assert.equal(editedVehicle.row.latitude, 30.216123)
  await dialog.waitFor({ state: 'hidden' })
  await admin.page.getByRole('button', { name: '添加车辆', exact: true }).click()
  dialog = visibleDialog(admin.page, '添加车辆')
  assert.equal(await formItem(admin.page, dialog, '车辆编号').locator('input').inputValue(), '')
  assert.equal(await formItem(admin.page, dialog, '投放时间').locator('input').inputValue(), '')
  assert.equal(await formItem(admin.page, dialog, '电量 (%)').locator('input').inputValue(), '100')
  assert.equal(await formItem(admin.page, dialog, '纬度').locator('input').inputValue(), '')
  assert.equal(await formItem(admin.page, dialog, '经度').locator('input').inputValue(), '')
  await fill(admin.page, dialog, '车辆编号', `${prefix}-NEW`)
  await choose(admin.page, dialog, '停车点', source.name)
  const newVehicleResult = await mutate(admin.page, 'POST', '/api/vehicles', () => dialog.getByRole('button', { name: '保存', exact: true }).click())
  const newVehicle = remember('vehicles', newVehicleResult.row)
  assert.notEqual(newVehicle.id, vehicle.id)
  assert.equal(newVehicle.batteryLevel, 100)
  assert.equal(newVehicle.latitude, null)
  assert.equal(newVehicle.longitude, null)
  assert.equal(newVehicleResult.payload.deploymentTime, null)
  assert.ok(!('id' in newVehicleResult.payload) && !('status' in newVehicleResult.payload))
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(admin.page, newVehicle.vehicleNumber).waitFor()
  await screenshot(admin.page, 'live-admin-edit-to-new-vehicle')

  await navigate(admin, '/workorders', '.workorders', ['work-orders', 'personnel', 'parking-lots', 'vehicles'])
  await admin.page.getByRole('button', { name: '创建工单', exact: true }).click()
  dialog = visibleDialog(admin.page, '创建工单')
  await choose(admin.page, dialog, '工单类型', '换电')
  await choose(admin.page, dialog, '车辆编号', vehicle.vehicleNumber)
  await fill(admin.page, dialog, '描述', `${prefix}-换电工单`)
  const order = remember('work-orders', (await mutate(admin.page, 'POST', '/api/work-orders', () => dialog.getByRole('button', { name: '保存', exact: true }).click())).row)
  assert.equal(order.vehicleId, vehicle.id)
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(admin.page, order.orderNumber).getByRole('button', { name: '派单', exact: true }).click()
  dialog = visibleDialog(admin.page, '分配运维人员')
  await choose(admin.page, dialog, '运维人员', person.name)
  const assigned = await mutate(admin.page, 'POST', `/api/work-orders/${order.id}/assign`, () => dialog.getByRole('button', { name: '确认分配', exact: true }).click())
  assert.equal(assigned.row.personnelId, person.id)
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(admin.page, order.orderNumber).getByText('已派单', { exact: true }).waitFor()
  await mutate(admin.page, 'POST', `/api/work-orders/${order.id}/accept`, () => tableRow(admin.page, order.orderNumber).getByRole('button', { name: '接单', exact: true }).click())
  await tableRow(admin.page, order.orderNumber).getByText('已接单', { exact: true }).waitFor()
  await mutate(admin.page, 'POST', `/api/work-orders/${order.id}/start`, () => tableRow(admin.page, order.orderNumber).getByRole('button', { name: '开始', exact: true }).click())
  await tableRow(admin.page, order.orderNumber).getByText('执行中', { exact: true }).waitFor()
  await tableRow(admin.page, order.orderNumber).getByRole('button', { name: '完成', exact: true }).click()
  dialog = visibleDialog(admin.page, '完成工单')
  await fill(admin.page, dialog, '评价', `${prefix}-完成评价`)
  const completed = await mutate(admin.page, 'POST', `/api/work-orders/${order.id}/complete`, () => dialog.getByRole('button', { name: '确认完成', exact: true }).click())
  assert.equal(completed.row.status, 'COMPLETED')
  await dialog.waitFor({ state: 'hidden' })
  await tableRow(admin.page, order.orderNumber).getByText('已完成', { exact: true }).waitFor()
  assert.equal((await api(admin, 'GET', `vehicles/${vehicle.id}`)).batteryLevel, 100)
  assert.equal((await api(admin, 'GET', `personnel/${person.id}`)).status, 'AVAILABLE')
  await screenshot(admin.page, 'live-admin-completed-work-order')

  const target = remember('parking-lots', await api(admin, 'POST', 'parking-lots', parkingPayload({ name: `${prefix}-目标停车点`, location: '北门', totalSpaces: 5, description: '调度目标', latitude: 30.216, longitude: 103.872 })))
  await navigate(admin, '/workorders', '.workorders', ['work-orders', 'personnel', 'parking-lots', 'vehicles'])
  await admin.page.getByRole('button', { name: '创建工单', exact: true }).click()
  dialog = visibleDialog(admin.page, '创建工单')
  await choose(admin.page, dialog, '工单类型', '调度')
  await choose(admin.page, dialog, '车辆编号', vehicle.vehicleNumber)
  await choose(admin.page, dialog, '原停车点', source.name)
  await choose(admin.page, dialog, '目标停车点', target.name)
  await fill(admin.page, dialog, '描述', `${prefix}-调度工单`)
  const dispatchResult = await mutate(admin.page, 'POST', '/api/work-orders', () => dialog.getByRole('button', { name: '保存', exact: true }).click())
  const dispatch = remember('work-orders', dispatchResult.row)
  assert.equal(dispatchResult.payload.type, 'DISPATCH')
  assert.equal(dispatchResult.payload.vehicleId, vehicle.id)
  assert.equal(dispatchResult.payload.sourceParkingLotId, source.id)
  assert.equal(dispatchResult.payload.targetParkingLotId, target.id)
  await dialog.waitFor({ state: 'hidden' })
  await finishWorkOrderThroughUI(admin, dispatch, person, `${prefix}-完成调度评价`)
  const dispatchedVehicle = await api(admin, 'GET', `vehicles/${vehicle.id}`)
  assert.equal(dispatchedVehicle.parkingLotId, target.id)
  assert.equal(dispatchedVehicle.latitude, null)
  assert.equal(dispatchedVehicle.longitude, null)
  assert.equal((await api(admin, 'GET', `parking-lots/${source.id}`)).occupiedSpaces, 1)
  assert.equal((await api(admin, 'GET', `parking-lots/${target.id}`)).occupiedSpaces, 1)
  assert.equal((await api(admin, 'GET', `personnel/${person.id}`)).status, 'AVAILABLE')
  await screenshot(admin.page, 'live-admin-completed-dispatch')
  await navigate(admin, '/vehicles', '.vehicles', ['vehicles', 'parking-lots'])
  await tableRow(admin.page, vehicle.vehicleNumber).getByText(target.name, { exact: true }).waitFor()
  assert.deepEqual(pageErrors, [], 'Live pages must not emit JavaScript pageerror events')
  assert.deepEqual(consoleErrors, [], 'Live pages must not emit browser console errors')
} catch (error) {
  primaryError = error
  if (activePage && !activePage.isClosed()) {
    try { await screenshot(activePage, 'live-failure') } catch {}
  }
} finally {
  if (admin) {
    // Delete by reference dependency, including lots created after vehicles.
    const cleanupPriority = { violations: 0, accidents: 0, maintenance: 1, 'work-orders': 2, vehicles: 3, personnel: 4, stations: 5, 'parking-lots': 6 }
    const cleanup = [...created].reverse().sort((left, right) => cleanupPriority[left.resource] - cleanupPriority[right.resource])
    for (const { resource, id } of cleanup) {
      try {
        if (resource === 'work-orders') {
          const order = await api(admin, 'GET', `work-orders/${id}`)
          if (['PENDING', 'ASSIGNED', 'ACCEPTED'].includes(order.status)) await api(admin, 'POST', `work-orders/${id}/cancel`)
          else if (order.status === 'EXECUTING') await api(admin, 'POST', `work-orders/${id}/exception?reason=live-test-cleanup`)
        }
        await api(admin, 'DELETE', `${resource}/${id}`)
      } catch { cleanupErrors.push(`${resource}/${id}`) }
    }
  }
  await browser?.close()
}

if (primaryError || cleanupErrors.length) {
  console.error(redact(primaryError?.stack || `Fixture cleanup failed: ${cleanupErrors.join(', ')}`))
  process.exitCode = 1
} else {
  console.log(`Live browser checks passed: real login, ordinary-user read-only views, owned reports, administrator processing, accident/vehicle edit-to-add reset, calendar dates, complete battery-swap and dispatch workflows with real parking changes; ${screenshotCount} masked screenshots. Real API and database; AMap SDK stub.`)
}
