import test from 'node:test'
import assert from 'node:assert/strict'
import { createLifetime, createMarker, getPosition, loadAMap, markerContent, removeMarkers, subscribeAMapErrors, watchMapInitialization } from '../src/utils/map.js'

test('only actual coordinates in valid ranges are displayed; no parking or campus fallback', () => {
  for (const resource of [{}, { latitude: null, longitude: 103 }, { latitude: ' ', longitude: 103 }, { latitude: false, longitude: 103 }, { latitude: [], longitude: 103 }, { latitude: Infinity, longitude: 103 }, { latitude: 91, longitude: 103 }, { latitude: 30, longitude: 181 }, { latitude: 0, longitude: 0 }, { parkingLotId: 1 }]) assert.equal(getPosition(resource), null)
  assert.deepEqual(getPosition({ latitude: '30.2156', longitude: '103.8714' }), { lat: 30.2156, lng: 103.8714 })
  assert.deepEqual(getPosition({ latitude: 0, longitude: 10 }), { lat: 0, lng: 10 })
})

test('malicious resource text is inserted as plain DOM text, never parsed as HTML', () => {
  const documentStub = { createElement: () => ({ children: [], appendChild(child) { this.children.push(child) }, set innerHTML(value) { throw new Error('HTML must not be assigned') } }) }
  const attack = '<img src=x onerror=alert(1)>'
  const element = markerContent('vehicle-marker', [{ className: 'vehicle-name', text: attack }], documentStub)
  assert.equal(element.children[0].textContent, attack)
  assert.equal(element.children.length, 1)
})

test('route teardown cancels timers and removes the same native and SDK listeners', () => {
  const scheduled = new Map()
  const canceled = []
  let id = 0
  const timers = { setInterval(fn) { scheduled.set(++id, fn); return id }, setTimeout(fn) { scheduled.set(++id, fn); return id }, clearInterval(key) { canceled.push(key) }, clearTimeout(key) { canceled.push(key) } }
  const events = new Map()
  const native = { addEventListener(name, fn) { events.set(name, fn) }, removeEventListener(name, fn) { assert.equal(events.get(name), fn); events.delete(name) } }
  const sdk = { on(name, fn) { events.set(name, fn) }, off(name, fn) { assert.equal(events.get(name), fn); events.delete(name) } }
  const lifetime = createLifetime(timers)
  let called = 0
  lifetime.interval(() => called++, 30_000)
  lifetime.timeout(() => called++, 500)
  const sdkCallback = lifetime.listen(sdk, 'complete', () => called++)
  lifetime.listen(native, 'resize', () => called++)
  lifetime.dispose()
  lifetime.dispose()
  for (const fn of scheduled.values()) fn()
  sdkCallback()
  assert.equal(called, 0)
  assert.equal(lifetime.active, false)
  assert.deepEqual(canceled.sort(), [1, 2])
  assert.equal(events.size, 0)
})

test('replaced map markers release click listeners and detach from map', () => {
  let off = 0, detached = 0
  const sdk = { Marker: class { on(event, fn) { this.listener = fn } off(event, fn) { assert.equal(fn, this.listener); off++ } setMap(map) { assert.equal(map, null); detached++ } } }
  const marker = createMarker(sdk, {}, () => {})
  removeMarkers([marker])
  assert.equal(off, 1)
  assert.equal(detached, 1)
})

test('a failing SDK cleanup cannot retain the remaining listeners or timers', () => {
  const life = createLifetime()
  let released = false
  life.cleanup(() => { released = true })
  life.cleanup(() => { throw new Error('partial SDK initialization') })
  life.dispose()
  assert.equal(released, true)
})

function sdkHarness(configuration = { configured: true, key: 'test-public-key', serviceHost: '/_AMapService', securityConfigured: true }) {
  const scripts = [], requests = [], timers = new Map(), events = new Map(), logged = []
  let timerId = 0
  const window = {
    location: { href: 'http://localhost:5173/' },
    fetch: async (...args) => { requests.push(args); return { ok: true, json: async () => configuration } },
    setTimeout(callback, milliseconds) { timers.set(++timerId, { callback, milliseconds }); return timerId },
    clearTimeout(id) { timers.delete(id) },
    addEventListener(name, fn) { if (!events.has(name)) events.set(name, new Set()); events.get(name).add(fn) },
    removeEventListener(name, fn) { events.get(name)?.delete(fn) },
    console: Object.fromEntries(['error', 'warn', 'log'].map(name => [name, (...args) => logged.push(args)]))
  }
  const document = { createElement: () => ({ remove() { this.removed = true } }), head: { appendChild(script) { scripts.push(script) } } }
  const ready = sdk => {
    window.AMap = sdk || { Map: class {}, GeometryUtil: { isPointInPolygon() {} } }
    const callback = new URL(scripts.at(-1).src).searchParams.get('callback')
    window[callback]()
    return window.AMap
  }
  return { window, document, scripts, requests, timers, events, logged, ready }
}

async function settleScript(harness) {
  for (let index = 0; index < 20 && !harness.scripts.length; index++) await Promise.resolve()
  assert.ok(harness.scripts.length)
}

test('default loading reads backend public configuration once and sets the proxy before SDK insertion', async () => {
  const h = sdkHarness()
  h.window._AMapSecurityConfig = { securityJsCode: 'old-private-value', serviceHost: 'https://old-proxy.test/_AMapService' }
  const first = loadAMap({}, h.window, h.document)
  const second = loadAMap({}, h.window, h.document)
  assert.equal(first, second)
  await settleScript(h)
  assert.equal(h.requests.length, 1)
  assert.equal(h.requests[0][0], '/map/config')
  assert.equal(h.requests[0][1].cache, 'no-store')
  assert.deepEqual(h.window._AMapSecurityConfig, { serviceHost: 'http://localhost:5173/_AMapService' })
  const url = new URL(h.scripts[0].src)
  assert.equal(url.searchParams.get('plugin'), 'AMap.GeometryUtil')
  assert.equal(url.searchParams.has('security'), false)
  const sdk = h.ready()
  assert.equal(await first, sdk)
  assert.equal(await loadAMap({}, h.window, h.document), sdk)
  assert.equal(h.scripts.length, 1)
})

test('explicit legacy frontend settings override backend lookup; old Key without security remains usable', async () => {
  const h = sdkHarness()
  h.window._AMapSecurityConfig = { securityJsCode: 'old-private-value', serviceHost: 'https://old-proxy.test/_AMapService' }
  const loaded = loadAMap({ VITE_AMAP_KEY: 'explicit-test-key' }, h.window, h.document)
  await settleScript(h)
  assert.equal(h.requests.length, 0)
  assert.deepEqual(h.window._AMapSecurityConfig, {})
  assert.equal(new URL(h.scripts[0].src).searchParams.get('key'), 'explicit-test-key')
  h.ready()
  await loaded
  const direct = sdkHarness({ configured: true, key: 'legacy-test-key', serviceHost: '', securityConfigured: false })
  const backendLoaded = loadAMap({}, direct.window, direct.document)
  await settleScript(direct)
  assert.deepEqual(direct.window._AMapSecurityConfig, {})
  direct.ready()
  await backendLoaded
})

test('unconfigured backend and malformed proxies fail safely without retaining old security state', async () => {
  const h = sdkHarness({ configured: false, key: '', serviceHost: '', securityConfigured: false })
  h.window._AMapSecurityConfig = { securityJsCode: 'old-private-value' }
  await assert.rejects(loadAMap({}, h.window, h.document), { code: 'MAP_NOT_CONFIGURED' })
  assert.equal(h.scripts.length, 0)
  assert.deepEqual(h.window._AMapSecurityConfig, {})
  await assert.rejects(loadAMap({ VITE_AMAP_KEY: 'test-key', VITE_AMAP_SERVICE_HOST: 'javascript:alert(1)' }, h.window, h.document), { code: 'MAP_CONFIG_ERROR' })
  assert.equal(h.scripts.length, 0)
})

test('configuration failure and SDK network failure can retry with a fresh public configuration', async () => {
  const h = sdkHarness()
  const validFetch = h.window.fetch
  h.window.fetch = async () => { throw new Error('private-value') }
  await assert.rejects(loadAMap({}, h.window, h.document), error => error.code === 'MAP_CONFIG_ERROR' && !error.message.includes('private-value'))
  h.window.fetch = validFetch
  const failed = loadAMap({}, h.window, h.document)
  await settleScript(h)
  h.scripts[0].onerror()
  await assert.rejects(failed, { code: 'MAP_NETWORK_ERROR' })
  assert.equal(h.scripts[0].removed, true)
  const retry = loadAMap({}, h.window, h.document)
  for (let index = 0; index < 20 && h.scripts.length < 2; index++) await Promise.resolve()
  assert.equal(h.requests.length, 2)
  h.ready()
  await retry
})

test('backend configuration and SDK requests have separate bounded timeouts', async () => {
  const config = sdkHarness()
  config.window.fetch = (url, options) => new Promise((resolve, reject) => options.signal.addEventListener('abort', () => reject(new Error('private-network-details'))))
  const waitingConfig = loadAMap({}, config.window, config.document)
  const configTimeout = [...config.timers.values()].find(timer => timer.milliseconds === 8000)
  configTimeout.callback()
  await assert.rejects(waitingConfig, { code: 'MAP_CONFIG_TIMEOUT' })
  const sdk = sdkHarness()
  const waitingSDK = loadAMap({}, sdk.window, sdk.document)
  await settleScript(sdk)
  const sdkTimeout = [...sdk.timers.values()].find(timer => timer.milliseconds === 10000)
  const oldCallback = new URL(sdk.scripts[0].src).searchParams.get('callback')
  sdkTimeout.callback()
  await assert.rejects(waitingSDK, { code: 'MAP_LOAD_TIMEOUT' })
  const retry = loadAMap({}, sdk.window, sdk.document)
  for (let index = 0; index < 20 && sdk.scripts.length < 2; index++) await Promise.resolve()
  const newCallback = new URL(sdk.scripts[1].src).searchParams.get('callback')
  assert.notEqual(newCallback, oldCallback)
  sdk.window[oldCallback]()
  sdk.ready()
  await retry
})

test('geometry plugin initialization completes before the loading promise resolves', async () => {
  const h = sdkHarness()
  const loaded = loadAMap({}, h.window, h.document)
  await settleScript(h)
  let finishPlugin, resolved = false
  loaded.then(() => { resolved = true })
  const sdk = { Map: class {}, plugin(name, callback) { assert.equal(name, 'AMap.GeometryUtil'); finishPlugin = callback } }
  h.ready(sdk)
  await Promise.resolve()
  assert.equal(resolved, false)
  sdk.GeometryUtil = { isPointInPolygon() {} }
  finishPlugin()
  assert.equal(await loaded, sdk)
})

test('the SDK callback can finish geometry readiness after onload already requested the plugin', async () => {
  const h = sdkHarness()
  const loaded = loadAMap({}, h.window, h.document)
  await settleScript(h)
  let requests = 0
  h.window.AMap = { Map: class {}, plugin() { requests++ } }
  h.scripts[0].onload()
  assert.equal(requests, 1)
  h.window.AMap.GeometryUtil = { isPointInPolygon() {} }
  const callback = new URL(h.scripts[0].src).searchParams.get('callback')
  h.window[callback]()
  assert.equal(await loaded, h.window.AMap)
})

test('asynchronous SDK authentication errors are sanitized, invalidate cache and release global observers', async () => {
  const h = sdkHarness()
  const messages = []
  const original = h.window.console.error
  const unsubscribe = subscribeAMapErrors(error => messages.push(error), h.window)
  const loaded = loadAMap({}, h.window, h.document)
  await settleScript(h)
  h.ready()
  await loaded
  h.window.console.error('INVALID_USER_SCODE private-value')
  assert.equal(messages[0].code, 'MAP_AUTH_ERROR')
  assert.equal(messages[0].amapCode, 'INVALID_USER_SCODE')
  assert.equal(messages[0].message.includes('private-value'), false)
  assert.equal(h.logged.length, 0)
  const retry = loadAMap({}, h.window, h.document)
  for (let index = 0; index < 20 && h.scripts.length < 2; index++) await Promise.resolve()
  h.ready()
  await retry
  unsubscribe()
  assert.equal(h.window.console.error, original)
  assert.equal([...h.events.values()].reduce((sum, listeners) => sum + listeners.size, 0), 0)
})

test('SDK authentication failure rejects a pending load and cannot expose its raw error details', async () => {
  const h = sdkHarness()
  const loaded = loadAMap({}, h.window, h.document)
  await settleScript(h)
  h.window.console.warn({ info: 'INVALID_USER_KEY', message: 'private-value' })
  await assert.rejects(loaded, error => error.code === 'MAP_AUTH_ERROR' && !error.message.includes('private-value'))
  assert.equal(h.scripts[0].removed, true)
  assert.equal(h.logged.length, 0)
})

test('SDK deleted and expired Key code variants both become actionable authentication errors', () => {
  const h = sdkHarness()
  const codes = []
  const unsubscribe = subscribeAMapErrors(error => codes.push(error.amapCode), h.window)
  h.window.console.error('USERKEY_RECYCLED')
  h.window.console.error('USERKEY_EXPIRED')
  unsubscribe()
  assert.deepEqual(codes, ['USERKEY_RECYCLED', 'USERKEY_EXPIRED'])
})

test('map initialization watchdog cancels on complete and reports a bounded actionable timeout', () => {
  const h = sdkHarness()
  const life = createLifetime(h.window)
  const events = new Map(), errors = []
  const map = { on(name, fn) { events.set(name, fn) }, off(name, fn) { assert.equal(events.get(name), fn); events.delete(name) } }
  watchMapInitialization(map, life, error => errors.push(error), 15000, h.window)
  events.get('complete')()
  assert.equal(h.timers.size, 0)
  life.dispose()
  const timed = createLifetime(h.window)
  watchMapInitialization(map, timed, error => errors.push(error), 15000, h.window)
  const timeout = [...h.timers.values()][0]
  timeout.callback()
  assert.equal(errors[0].code, 'MAP_INIT_TIMEOUT')
  timed.dispose()
  assert.equal(events.size, 0)
})
