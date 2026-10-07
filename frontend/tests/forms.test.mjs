import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import vm from 'node:vm'
import * as forms from '../src/utils/forms.js'

const vehicles = [{ id: 1, vehicleNumber: 'EV-001', parkingLotId: 10 }, { id: 2, vehicleNumber: 'EV-002', parkingLotId: 11 }]
const facts = { vehicleId: 1, type: 'COLLISION', location: '教学楼', description: '车辆侧面碰撞', accidentTime: '2026-10-07T09:00:00+08:00' }

function view(name, symbols, overrides = {}) {
  const file = new URL(`../src/views/${name}.vue`, import.meta.url)
  let source = readFileSync(file, 'utf8').split('<script setup>')[1].split('</script>')[0]
    .replace(/^import[\s\S]*?from ['"][^'"]+['"]\r?\n/gm, '')
  if (['Incidents', 'UserIncidents'].includes(name)) {
    const hook = readFileSync(new URL('../src/features/incidents/useIncidentWorkspace.js', import.meta.url), 'utf8').replace(/^import[\s\S]*?from ['"][^'"]+['"]\r?\n/gm, '').replace('export function', 'function')
    source = hook + '\n' + source
  }
  const messages = []
  const getAll = async () => ({ success: true, data: [] })
  const api = Object.fromEntries(['vehicles', 'workOrders', 'personnel', 'parkingLots', 'maintenance', 'accounts', 'accidents', 'violations', 'stations'].map(key => [key, { getAll }]))
  for (const [key, value] of Object.entries(overrides.api || {})) api[key] = { ...api[key], ...value }
  const context = {
    ...forms, ref: value => ({ value }), reactive: value => value,
    computed: callback => ({ get value() { return callback() } }),
    onMounted() {}, onUnmounted() {}, watch() {}, AbortController,
    currentUser: { value: { id: 1, role: 'admin' } },
    useRouter: () => ({ push: async () => {} }),
    ElMessage: { success: value => messages.push(value), error: value => messages.push(value) },
    ElMessageBox: { confirm: async () => {} },
    ...overrides, api, ...Object.fromEntries(Object.keys(api).map(key => [key + "Api", api[key]]))
  }
  const instance = vm.runInNewContext(`${source}\n;({ ${symbols.join(', ')} })`, context)
  return { ...instance, messages, context }
}

test('resetting an edited form deletes generated numbers and unrelated state', () => {
  const form = { id: 3, accidentNumber: 'ACC-OLD', vehicleId: 2, insuranceProcessed: true, description: 'old' }
  forms.resetForm(form, { id: null, vehicleId: null, description: '' })
  assert.deepEqual(form, { id: null, vehicleId: null, description: '' })
  forms.resetForm(form, { id: null, vehicleId: null, description: '' }, { id: 4, vehicleId: 1, description: 'new', reporterAccountId: 8 })
  assert.deepEqual(form, { id: 4, vehicleId: 1, description: 'new' })
})

test('vehicle payload keeps editable asset facts and excludes old status and identifiers', () => {
  const payload = forms.vehiclePayload({ id: 9, vehicleNumber: ' EV-NEW ', parkingLotId: '10', deploymentTime: '2026-10-07T09:00:00', batteryLevel: 15, latitude: 30.2, longitude: 103.8, status: 'SCRAPPED', totalMileage: 600 })
  assert.deepEqual(payload, { vehicleNumber: 'EV-NEW', parkingLotId: 10, deploymentTime: '2026-10-07T09:00:00+08:00', batteryLevel: 15, latitude: 30.2, longitude: 103.8 })
  assert.throws(() => forms.vehiclePayload({ vehicleNumber: 'EV', batteryLevel: 101 }), /电量/)
  assert.throws(() => forms.vehiclePayload({ vehicleNumber: 'EV', batteryLevel: -1 }), /电量/)
})

test('coordinates accept zero but reject partial or out-of-range GPS', () => {
  const payload = forms.vehiclePayload({ vehicleNumber: 'EV', latitude: 0, longitude: 0 })
  assert.equal(payload.latitude, 0)
  assert.equal(payload.longitude, 0)
  assert.throws(() => forms.vehiclePayload({ vehicleNumber: 'EV', latitude: 30 }), /同时填写/)
  assert.throws(() => forms.vehiclePayload({ vehicleNumber: 'EV', latitude: 91, longitude: 103 }), /有效范围/)
})

test('battery-swap orders always identify an existing vehicle by ID', () => {
  assert.deepEqual(forms.workOrderPayload({ type: 'BATTERY_SWAP', vehicleId: '2', vehicleNumber: 'wrong', priority: 'NORMAL' }, vehicles), {
    type: 'BATTERY_SWAP', vehicleId: 2, sourceParkingLotId: null, targetParkingLotId: null, priority: 'NORMAL', description: ''
  })
  assert.throws(() => forms.workOrderPayload({ type: 'BATTERY_SWAP', vehicleNumber: 'EV-001' }, vehicles), /请选择车辆/)
  assert.throws(() => forms.workOrderPayload({ type: 'BATTERY_SWAP', vehicleId: 99 }, vehicles), /不存在/)
})

test('dispatch orders keep real parking IDs and require distinct endpoints', () => {
  const payload = forms.workOrderPayload({ type: 'DISPATCH', vehicleId: 1, sourceParkingLotId: 10, targetParkingLotId: 11, sourceArea: 'old name', targetArea: 'old name' }, vehicles)
  assert.equal(payload.sourceParkingLotId, 10)
  assert.equal(payload.targetParkingLotId, 11)
  assert.equal(payload.sourceArea, undefined)
  assert.throws(() => forms.workOrderPayload({ type: 'DISPATCH', vehicleId: 1, sourceParkingLotId: 10, targetParkingLotId: 10 }, vehicles), /不能相同/)
  assert.throws(() => forms.workOrderPayload({ type: 'DISPATCH', vehicleId: 1 }, vehicles), /目标停车点/)
  assert.equal(forms.workOrderPayload({ type: 'DISPATCH', vehicleId: 1, targetParkingLotId: 11 }, vehicles).sourceParkingLotId, null)
})

test('ordinary event creation strips spoofed ownership and processing fields', () => {
  const hostile = { ...facts, id: 1, accidentNumber: 'OLD', reporterAccountId: 999, status: 'CLOSED', handlingResult: 'resolved', responsibility: 'someone', causeAnalysis: 'admin conclusion', estimatedCost: 200, insuranceProcessed: true }
  assert.deepEqual(forms.accidentPayload(hostile, vehicles), facts)
  assert.deepEqual(forms.violationPayload({ ...hostile, type: 'ILLEGAL_PARKING', violationTime: facts.accidentTime }, vehicles), {
    vehicleId: 1, type: 'ILLEGAL_PARKING', location: facts.location, description: facts.description, violationTime: facts.accidentTime
  })
})

test('administrator accident edits expose only the supported processing fields', () => {
  const payload = forms.accidentPayload({ ...facts, status: 'INVESTIGATING', causeAnalysis: '检查', responsibility: '待定', estimatedCost: 0, handlingResult: '已联系', accidentNumber: 'OLD', insuranceProcessed: true }, vehicles, true)
  assert.equal(payload.status, 'INVESTIGATING')
  assert.equal(payload.handlingResult, '已联系')
  assert.equal(payload.estimatedCost, 0)
  assert.equal(payload.insuranceProcessed, undefined)
  assert.equal(payload.accidentNumber, undefined)
})

test('required report facts fail before sending a request', () => {
  assert.throws(() => forms.accidentPayload({ ...facts, location: ' ' }, vehicles), /位置/)
  assert.throws(() => forms.violationPayload({ ...facts, description: '' }, vehicles), /事件描述/)
})

test('station payload excludes inventory summaries and generated station code', () => {
  assert.deepEqual(forms.stationPayload({ stationName: '换电站', address: '北门', totalSlots: 10, latitude: null, longitude: null, stationCode: 'OLD', totalBatteries: 99, availableSlots: 99, availableBatteries: 99, chargingSlots: 99 }), {
    stationName: '换电站', address: '北门', totalSlots: 10, latitude: null, longitude: null
  })
})

test('parking payload excludes old occupancy and validates capacity', () => {
  assert.deepEqual(forms.parkingPayload({ id: 3, name: '北门', location: '', totalSpaces: 12, occupiedSpaces: 99, description: '', latitude: null, longitude: null }), {
    name: '北门', location: '', totalSpaces: 12, description: '', latitude: null, longitude: null
  })
  assert.throws(() => forms.parkingPayload({ name: '北门', totalSpaces: 0 }), /至少/)
})

test('personnel join dates preserve Shanghai calendar day and optional employee numbers', () => {
  assert.deepEqual(forms.personnelPayload({ name: '人员', employeeNumber: '', phone: '', shiftSchedule: '', joinDate: '2026-10-07' }, true), { name: '人员', phone: '', shiftSchedule: '', joinDate: '2026-10-07' })
  assert.equal(forms.toDateOnly(new Date('2026-10-06T16:00:00Z')), '2026-10-07')
  assert.equal(forms.toDateOnly('2026-10-07T23:00:00'), '2026-10-07')
})

test('datetime serialization preserves the Shanghai wall clock and UTC instant', () => {
  assert.equal(forms.toShanghaiDateTime('2026-10-07T09:00:00'), '2026-10-07T09:00:00+08:00')
  assert.equal(forms.toShanghaiDateTime('2026-10-07T01:00:00Z'), '2026-10-07T09:00:00+08:00')
  assert.equal(forms.toShanghaiDateTime(new Date('2026-10-06T16:00:00Z')), '2026-10-07T00:00:00+08:00')
  assert.equal(forms.toShanghaiDateTime('2026-10-07'), '2026-10-07T00:00:00+08:00')
  assert.equal(forms.toDateOnly(null), null)
  assert.throws(() => forms.toDateOnly('2026-02-30'), /日期无效/)
  assert.throws(() => forms.toShanghaiDateTime('2026-02-30T09:00:00+08:00'), /日期无效/)
  assert.throws(() => forms.toShanghaiDateTime('2026-10-07T25:00:00'), /时间无效/)
})

test('maintenance payload changes vehicle by real ID and emits explicit dates', () => {
  const payload = forms.maintenancePayload({ vehicleId: 2, vehicleNumber: 'EV-001', type: 'REGULAR', cost: 0, maintenanceDate: '2026-10-07', nextMaintenanceDate: '2026-11-07' }, vehicles)
  assert.equal(payload.vehicleId, 2)
  assert.equal(payload.vehicleNumber, undefined)
  assert.equal(payload.maintenanceDate, '2026-10-07')
  assert.equal(payload.nextMaintenanceDate, '2026-11-07')
  assert.throws(() => forms.maintenancePayload({ vehicleId: 1, type: 'REGULAR', cost: 0 }, vehicles), /维保日期/)
  assert.throws(() => forms.maintenancePayload({ vehicleId: 1, type: 'REGULAR', cost: 0, maintenanceDate: '2026-10-07', nextMaintenanceDate: '2026-10-06' }, vehicles), /不能早于/)
  assert.equal(forms.resolveVehicleId({ vehicleId: 2, vehicleNumber: 'EV-001' }, vehicles), 2)
  assert.equal(forms.resolveVehicleId({ vehicleNumber: 'EV-001' }, vehicles), 1)
})

test('server conflict reasons take priority over generic HTTP messages', () => {
  assert.equal(forms.getErrorMessage({ message: 'Request failed with status code 409', response: { data: { message: '至少保留一个管理员账号' } } }), '至少保留一个管理员账号')
  assert.equal(forms.getErrorMessage({ response: { data: { detail: '无权执行此操作' } } }), '无权执行此操作')
})

test('actual accident UI edit-to-add flow resets old identity before submitting facts', async () => {
  let submitted
  const page = view('Incidents', ['accidentForm', 'vehicles', 'showAccidentEditDialog', 'showAccidentAddDialog', 'handleAccidentSave'], { api: { accidents: { create: async payload => { submitted = payload } } } })
  page.vehicles.value = vehicles
  page.showAccidentEditDialog({ ...facts, id: 5, accidentNumber: 'OLD', vehicleId: 2, status: 'CLOSED', insuranceProcessed: true })
  page.showAccidentAddDialog()
  assert.equal(page.accidentForm.id, null)
  assert.equal(page.accidentForm.vehicleId, null)
  assert.equal(page.accidentForm.accidentNumber, undefined)
  assert.equal(page.accidentForm.insuranceProcessed, undefined)
  Object.assign(page.accidentForm, facts)
  await page.handleAccidentSave()
  assert.deepEqual(submitted, facts)
})

test('actual user report UI sends only event facts', async () => {
  let submitted
  const page = view('UserIncidents', ['accidentForm', 'vehicles', 'handleAccidentSave'], { api: { accidents: { create: async payload => { submitted = payload } } } })
  page.vehicles.value = vehicles
  Object.assign(page.accidentForm, facts, { status: 'CLOSED', reporterAccountId: 8, insuranceProcessed: true })
  await page.handleAccidentSave()
  assert.deepEqual(submitted, facts)
})

test('actual vehicle UI rejects ordinary-user mutations even if handlers are invoked', async () => {
  let mutations = 0
  const page = view('Vehicles', ['vehicleForm', 'showAddDialog', 'handleSave', 'handleDelete', 'handleStatusChange'], {
    currentUser: { value: { role: 'user' } }, api: { vehicles: { create: async () => mutations++, delete: async () => mutations++, updateStatus: async () => mutations++ } }
  })
  page.showAddDialog()
  Object.assign(page.vehicleForm, { vehicleNumber: 'EV', batteryLevel: 100 })
  await page.handleSave()
  await page.handleDelete({ id: 1 })
  await page.handleStatusChange()
  assert.equal(mutations, 0)
})

test('actual work order UI binds a real vehicle and parking IDs', async () => {
  let submitted
  const page = view('WorkOrders', ['workOrderForm', 'vehicles', 'handleVehicleChange', 'handleSave'], { api: { workOrders: { create: async payload => { submitted = payload } } } })
  page.vehicles.value = vehicles
  page.workOrderForm.vehicleId = 1
  page.handleVehicleChange(1)
  page.workOrderForm.targetParkingLotId = 11
  await page.handleSave()
  assert.equal(submitted.vehicleId, 1)
  assert.equal(submitted.sourceParkingLotId, 10)
  assert.equal(submitted.targetParkingLotId, 11)
  assert.equal(submitted.vehicleNumber, undefined)
})

test('actual account UI retains the server last-admin conflict in its edit dialog', async () => {
  const error = { message: '409', response: { data: { message: '至少保留一个管理员账号' } } }
  const page = view('Accounts', ['form', 'formRef', 'formError', 'dialogVisible', 'handleEdit', 'handleSubmit'], { api: { accounts: { update: async () => { throw error } } }, setCurrentUser() {} })
  page.handleEdit({ id: 1, username: 'administrator', name: '管理员', role: 'admin' })
  page.form.role = 'user'
  page.formRef.value = { validate: async () => {} }
  await page.handleSubmit()
  assert.equal(page.formError.value, '至少保留一个管理员账号')
  assert.equal(page.dialogVisible.value, true)
})

test('self-demotion navigates away without reloading the administrator-only account list', async () => {
  const destinations = []
  let loads = 0
  const updated = { id: 1, username: 'administrator', name: '管理员', role: 'user' }
  const page = view('Accounts', ['form', 'formRef', 'handleEdit', 'handleSubmit'], {
    useRouter: () => ({ push: async path => destinations.push(path) }), setCurrentUser() {},
    api: { accounts: { update: async () => ({ data: updated }), getAll: async () => { loads++; throw new Error('403') } } }
  })
  page.handleEdit({ ...updated, role: 'admin' })
  page.form.role = 'user'
  page.formRef.value = { validate: async () => {} }
  await page.handleSubmit()
  assert.deepEqual(destinations, ['/user-dashboard'])
  assert.equal(loads, 0)
})

test('changing the current account password clears the revoked session before reloading data', async () => {
  let cleared = 0, loads = 0
  const destinations = []
  const updated = { id: 1, username: 'administrator', name: '管理员', role: 'admin' }
  const page = view('Accounts', ['form', 'formRef', 'handleEdit', 'handleSubmit'], {
    useRouter: () => ({ push: async path => destinations.push(path) }), setCurrentUser() {}, clearSession: () => cleared++,
    api: { accounts: { update: async () => ({ data: updated }), getAll: async () => { loads++; throw new Error('401') } } }
  })
  page.handleEdit(updated)
  page.form.password = 'test-only-password'
  page.formRef.value = { validate: async () => {} }
  await page.handleSubmit()
  assert.equal(cleared, 1)
  assert.deepEqual(destinations, ['/login'])
  assert.equal(loads, 0)
})

test('actual asset forms reset all old workflow and inventory data after editing', () => {
  const vehicle = view('Vehicles', ['vehicleForm', 'showEditDialog', 'showAddDialog'])
  vehicle.showEditDialog({ id: 1, vehicleNumber: 'EV-OLD', status: 'SCRAPPED', batteryLevel: 4, latitude: 30, longitude: 103 })
  vehicle.showAddDialog()
  assert.equal(vehicle.vehicleForm.id, null)
  assert.equal(vehicle.vehicleForm.batteryLevel, 100)
  assert.equal(vehicle.vehicleForm.latitude, null)
  assert.equal(vehicle.vehicleForm.status, undefined)
  const station = view('Stations', ['stationForm', 'showEditDialog', 'showAddDialog'])
  station.showEditDialog({ id: 3, stationName: '旧站', totalSlots: 15, totalBatteries: 99, stationCode: 'OLD' })
  station.showAddDialog()
  assert.equal(station.stationForm.id, null)
  assert.equal(station.stationForm.stationCode, undefined)
  assert.equal(station.stationForm.totalBatteries, undefined)
})
