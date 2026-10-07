import test from 'node:test'
import assert from 'node:assert/strict'
import { createLifetime } from '../src/utils/map.js'
import { createMapController, safelyDestroyMap, safelyRemoveMarkers } from '../src/components/mapController.js'

class MapProbe {
  constructor() { this.events = new Map(); this.destroyed = false }
  on(event, callback) { if (!this.events.has(event)) this.events.set(event, new Set()); this.events.get(event).add(callback) }
  off(event, callback) { this.events.get(event)?.delete(callback) }
  emit(event, data) { for (const callback of [...this.events.get(event) || []]) callback(data) }
  destroy() { this.destroyed = true }
  get listenerCount() { return [...this.events.values()].reduce((count, set) => count + set.size, 0) }
}

function setup(load = async () => ({})) {
  const state = { value: { phase: 'loading', kind: 'loading', message: '' } }
  const lifetime = createLifetime()
  const subscriptions = new Set()
  const maps = []
  let cleanups = 0
  const controller = createMapController({
    state, lifetime, load, makeLifetime: createLifetime,
    subscribe: callback => { subscriptions.add(callback); return () => subscriptions.delete(callback) },
    watch: (map, attempt, error) => attempt.listen(map, 'error', error),
    cleanup: () => { cleanups++; for (const map of maps) safelyDestroyMap(map) }
  })
  return { controller, state, lifetime, maps, subscriptions, get cleanups() { return cleanups } }
}

test('a missing key remains recoverable and retry does not retain the failed subscription', async () => {
  let failures = 1
  const probe = setup(async () => {
    if (failures--) throw Object.assign(new Error('地图未配置；列表仍可使用'), { code: 'MAP_NOT_CONFIGURED' })
    return {}
  })
  assert.equal(await probe.controller.start(() => assert.fail('Must not initialize without the SDK')), false)
  assert.equal(probe.state.value.kind, 'configuration')
  assert.equal(probe.subscriptions.size, 0)
  const map = new MapProbe()
  probe.maps.push(map)
  let draws = 0
  await probe.controller.start(() => probe.controller.track(map, () => draws++))
  assert.equal(probe.state.value.phase, 'loading')
  map.emit('complete')
  map.emit('complete')
  assert.equal(draws, 1)
  assert.equal(probe.state.value.phase, 'ready')
  probe.lifetime.dispose()
  assert.equal(probe.subscriptions.size, 0)
  assert.equal(map.listenerCount, 0)
  assert.equal(map.destroyed, true)
})

test('a synchronous map constructor exception becomes visible UI state without rejection', async () => {
  const probe = setup()
  assert.equal(await probe.controller.start(() => { throw new Error('SDK constructor failed') }), false)
  assert.equal(probe.state.value.phase, 'error')
  assert.equal(probe.state.value.kind, 'render')
  assert.equal(probe.cleanups, 1)
  assert.equal(probe.subscriptions.size, 0)
  probe.lifetime.dispose()
})

test('a marker rendering exception removes the map and listeners before the next attempt', async () => {
  const probe = setup()
  const first = new MapProbe()
  probe.maps.push(first)
  await probe.controller.start(() => probe.controller.track(first, () => { throw new Error('marker attach failed') }))
  first.emit('complete')
  assert.equal(probe.state.value.kind, 'render')
  assert.equal(first.listenerCount, 0)
  assert.equal(first.destroyed, true)
  const next = new MapProbe()
  probe.maps.push(next)
  await probe.controller.start(() => probe.controller.track(next, () => {}))
  next.emit('complete')
  assert.equal(probe.state.value.phase, 'ready')
  assert.equal(probe.subscriptions.size, 1)
  probe.lifetime.dispose()
  assert.equal(probe.subscriptions.size, 0)
  assert.equal(next.listenerCount, 0)
})

test('a page with two maps is ready only when both finish their own rendering', async () => {
  const probe = setup()
  const first = new MapProbe(), second = new MapProbe()
  probe.maps.push(first, second)
  const drawn = []
  await probe.controller.start(() => {
    probe.controller.track(first, () => drawn.push('parking'))
    probe.controller.track(second, () => drawn.push('vehicles'))
  })
  first.emit('complete')
  assert.equal(probe.state.value.phase, 'loading')
  second.emit('complete')
  assert.equal(probe.state.value.phase, 'ready')
  assert.deepEqual(drawn, ['parking', 'vehicles'])
  probe.lifetime.dispose()
  assert.equal(first.listenerCount + second.listenerCount, 0)
})

test('a delayed SDK promise cannot construct a map after leaving the page', async () => {
  let resolveSDK
  const probe = setup(() => new Promise(resolve => { resolveSDK = resolve }))
  let initialized = false
  const pending = probe.controller.start(() => { initialized = true })
  probe.lifetime.dispose()
  resolveSDK({})
  assert.equal(await pending, false)
  assert.equal(initialized, false)
  assert.equal(probe.subscriptions.size, 0)
})

test('async authentication and timeout failures retain distinct useful error categories', async () => {
  const probe = setup()
  const map = new MapProbe()
  probe.maps.push(map)
  await probe.controller.start(() => probe.controller.track(map, () => {}))
  map.emit('error', Object.assign(new Error('地图鉴权失败，请检查配置'), { code: 'MAP_AUTH_ERROR' }))
  assert.equal(probe.state.value.kind, 'configuration')
  assert.equal(map.destroyed, true)
  const next = new MapProbe()
  probe.maps.push(next)
  await probe.controller.start(() => probe.controller.track(next, () => {}))
  next.emit('error', Object.assign(new Error('地图初始化超时，请检查网络与Key'), { code: 'MAP_INIT_TIMEOUT' }))
  assert.equal(probe.state.value.kind, 'network')
  probe.lifetime.dispose()
})

test('refresh rendering fails safely and ignores late click handlers after cleanup', async () => {
  const probe = setup()
  const map = new MapProbe()
  probe.maps.push(map)
  let clicks = 0
  await probe.controller.start(() => {
    probe.controller.track(map, () => {})
    probe.controller.listen(map, 'click', () => clicks++)
  })
  map.emit('complete')
  map.emit('click')
  assert.equal(clicks, 1)
  probe.controller.render(() => { throw new Error('refresh marker failure') })
  map.emit('click')
  assert.equal(clicks, 1)
  assert.equal(map.listenerCount, 0)
  assert.equal(probe.state.value.phase, 'error')
  probe.lifetime.dispose()
})

test('one malformed SDK object does not prevent cleaning the remaining objects', () => {
  const removed = []
  safelyRemoveMarkers([{ id: 1 }, { id: 2 }], markers => { if (markers[0].id === 1) throw new Error('bad marker'); removed.push(markers[0].id) })
  assert.deepEqual(removed, [2])
  assert.doesNotThrow(() => safelyDestroyMap({ destroy() { throw new Error('partial map') } }))
})
