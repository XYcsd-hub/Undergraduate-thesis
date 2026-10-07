// Only reported, finite coordinates represent a resource location.
export function getPosition(resource) {
  const rawLat = resource?.latitude
  const rawLng = resource?.longitude
  const missing = value => value == null || typeof value === 'boolean' || typeof value === 'object' || (typeof value === 'string' && !value.trim())
  if (missing(rawLat) || missing(rawLng)) return null
  const lat = Number(rawLat)
  const lng = Number(rawLng)
  if (!Number.isFinite(lat) || !Number.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180 || (lat === 0 && lng === 0)) return null
  return { lat, lng }
}

// Marker contents are DOM nodes: business text must never become HTML.
export function markerContent(className, lines = [], documentRef = document) {
  const root = documentRef.createElement('div')
  root.className = className
  for (const line of lines) {
    const child = documentRef.createElement('div')
    child.className = line.className || ''
    child.textContent = String(line.text ?? '')
    root.appendChild(child)
  }
  return root
}

const markerListeners = new WeakMap()

export function createMarker(sdk, options, onClick) {
  const marker = new sdk.Marker(options)
  if (onClick) {
    marker.on('click', onClick)
    markerListeners.set(marker, onClick)
  }
  return marker
}

export function removeMarkers(markers) {
  for (const marker of markers) {
    const listener = markerListeners.get(marker)
    if (listener) marker.off('click', listener)
    markerListeners.delete(marker)
    marker.setMap(null)
  }
}

// Deferred work, polling and listeners all share the same view lifetime.
export function createLifetime(timerHost = globalThis) {
  let active = true
  const cleanups = []
  return {
    get active() { return active },
    cleanup(fn) { cleanups.push(fn) },
    listen(target, event, listener) {
      const guarded = (...args) => { if (active) listener(...args) }
      if (target.addEventListener) {
        target.addEventListener(event, guarded)
        cleanups.push(() => target.removeEventListener(event, guarded))
      } else {
        target.on(event, guarded)
        cleanups.push(() => target.off(event, guarded))
      }
      return guarded
    },
    interval(fn, milliseconds) {
      const id = timerHost.setInterval(() => { if (active) fn() }, milliseconds)
      cleanups.push(() => timerHost.clearInterval(id))
      return id
    },
    timeout(fn, milliseconds) {
      const id = timerHost.setTimeout(() => { if (active) fn() }, milliseconds)
      cleanups.push(() => timerHost.clearTimeout(id))
      return id
    },
    cancelTimeout(id) { timerHost.clearTimeout(id) },
    dispose() {
      if (!active) return
      active = false
      for (const cleanup of cleanups.splice(0).reverse()) {
        try { cleanup() } catch { /* Continue releasing other resources after a partial SDK failure. */ }
      }
    }
  }
}

export const CAMPUS_CENTER = { lat: 30.2156, lng: 103.8714 }
export const CAMPUS_PATH = [[103.8670, 30.2200], [103.8760, 30.2190], [103.8750, 30.2110], [103.8665, 30.2120]]

const sdkLoads = new WeakMap()
const errorObservers = new WeakMap()
const attemptNumbers = new WeakMap()
const AUTH_MESSAGES = {
  INVALID_USER_KEY: '地图 Key 无效或已过期，请检查后端的高德 JS API 配置',
  INVALID_USER_SCODE: '地图安全验证失败，请检查安全代理及其与 Key 对应的安全配置',
  INVALID_USER_DOMAIN: '地图当前访问地址未获授权，请检查高德域名白名单',
  USERKEY_PLAT_NOMATCH: '地图 Key 类型不匹配，请使用高德 Web 端 JS API Key',
  USER_KEY_RECYCLED: '地图 Key 已被删除，请更新后端地图配置',
  USERKEY_RECYCLED: '地图 Key 已被删除，请更新后端地图配置',
  USERKEY_EXPIRED: '地图 Key 已过期，请更新后端地图配置',
  INVALID_USER_SIGNATURE: '地图安全签名验证失败，请检查安全代理配置',
  INSUFFICIENT_PRIVILEGES: '地图服务权限不足，请检查高德 Key 的服务权限'
}

function mapFailure(message, code, amapCode) {
  return Object.assign(new Error(message), { code, ...(amapCode ? { amapCode } : {}) })
}

function authFailure(value) {
  const items = Array.isArray(value) ? value : [value]
  for (const item of items) {
    const text = typeof item === 'string' ? item : [item?.info, item?.code, item?.message, item?.reason?.message, item?.error?.message].filter(value => typeof value === 'string').join(' ')
    const code = Object.keys(AUTH_MESSAGES).find(code => new RegExp(`\\b${code}\\b`).test(text))
    if (code) return mapFailure(AUTH_MESSAGES[code], 'MAP_AUTH_ERROR', code)
  }
  return null
}

function invalidateSDK(windowRef) {
  const state = sdkLoads.get(windowRef)
  if (state) state.invalid = true
  else if (windowRef.AMap) sdkLoads.set(windowRef, { invalid: true, script: null })
}

// SDK authentication can fail after its script has loaded. Observe only known
// AMap codes and pass a fixed message, never raw payloads, URLs or credentials.
export function subscribeAMapErrors(listener, windowRef = window) {
  let observer = errorObservers.get(windowRef)
  if (!observer) {
    const listeners = new Set()
    const cleanup = []
    const emit = error => {
      invalidateSDK(windowRef)
      for (const callback of [...listeners]) {
        try { callback(error) } catch { /* One failed view must not block other SDK observers. */ }
      }
    }
    const handle = event => {
      const error = authFailure([event?.message, event?.error, event?.reason])
      if (error) { event.preventDefault?.(); emit(error) }
    }
    for (const event of ['error', 'unhandledrejection']) {
      windowRef.addEventListener?.(event, handle)
      cleanup.push(() => windowRef.removeEventListener?.(event, handle))
    }
    for (const name of ['error', 'warn', 'log']) {
      const original = windowRef.console?.[name]
      if (typeof original !== 'function') continue
      const wrapped = (...values) => {
        const error = authFailure(values)
        if (error) emit(error)
        else original.apply(windowRef.console, values)
      }
      windowRef.console[name] = wrapped
      cleanup.push(() => { if (windowRef.console[name] === wrapped) windowRef.console[name] = original })
    }
    observer = { listeners, cleanup }
    errorObservers.set(windowRef, observer)
  }
  observer.listeners.add(listener)
  return () => {
    observer.listeners.delete(listener)
    if (!observer.listeners.size && errorObservers.get(windowRef) === observer) {
      for (const cleanup of observer.cleanup) cleanup()
      errorObservers.delete(windowRef)
    }
  }
}

export function watchMapInitialization(map, lifetime, onError, timeoutMs = 15000, windowRef = window) {
  let complete = false
  const timeout = lifetime.timeout(() => {
    if (complete) return
    invalidateSDK(windowRef)
    onError(mapFailure('地图未能完成初始化，请检查网络、Key、域名白名单及安全代理后重试', 'MAP_INIT_TIMEOUT'))
  }, timeoutMs)
  lifetime.listen(map, 'complete', () => { complete = true; lifetime.cancelTimeout(timeout) })
  lifetime.listen(map, 'error', value => {
    lifetime.cancelTimeout(timeout)
    const error = authFailure(value) || mapFailure('地图服务初始化失败，请检查网络及地图配置后重试', 'MAP_INIT_ERROR')
    invalidateSDK(windowRef)
    onError(error)
  })
}

function clearLegacySecurityCode(windowRef) {
  const previous = windowRef._AMapSecurityConfig
  if (previous && typeof previous === 'object' && 'securityJsCode' in previous) windowRef._AMapSecurityConfig = previous.serviceHost ? { serviceHost: previous.serviceHost } : {}
}

async function mapConfiguration(configuration, windowRef) {
  const explicitKey = typeof configuration.VITE_AMAP_KEY === 'string' ? configuration.VITE_AMAP_KEY.trim() : ''
  if (explicitKey) return { key: explicitKey, serviceHost: configuration.VITE_AMAP_SERVICE_HOST || '' }
  if (typeof windowRef.fetch !== 'function') throw mapFailure('无法读取地图配置，请检查后端服务后重试', 'MAP_CONFIG_ERROR')
  const controller = new (windowRef.AbortController || globalThis.AbortController)()
  let timedOut = false
  const timeout = windowRef.setTimeout(() => { timedOut = true; controller.abort() }, 8000)
  try {
    const response = await windowRef.fetch('/map/config', { cache: 'no-store', signal: controller.signal })
    if (!response.ok) throw new Error()
    const data = await response.json()
    if (typeof data?.configured !== 'boolean' || typeof data.key !== 'string' || typeof data.serviceHost !== 'string' || typeof data.securityConfigured !== 'boolean') throw new Error()
    if (!data.configured || !data.key.trim()) throw mapFailure('地图未配置；车辆和停车点列表仍可正常使用', 'MAP_NOT_CONFIGURED')
    return { key: data.key.trim(), serviceHost: configuration.VITE_AMAP_SERVICE_HOST || data.serviceHost }
  } catch (error) {
    if (error?.code === 'MAP_NOT_CONFIGURED') throw error
    throw mapFailure(timedOut ? '读取地图配置超时，请检查后端服务后重试' : '无法读取地图配置，请检查后端服务后重试', timedOut ? 'MAP_CONFIG_TIMEOUT' : 'MAP_CONFIG_ERROR')
  } finally {
    windowRef.clearTimeout(timeout)
  }
}

function applySecurityConfig(serviceHost, windowRef) {
  // Replace the whole object so a previous direct securityJsCode or stale proxy
  // never survives a configuration change or an unconfigured loading attempt.
  windowRef._AMapSecurityConfig = {}
  if (!serviceHost) return
  try {
    const proxy = new URL(serviceHost, windowRef.location.href)
    if (!['http:', 'https:'].includes(proxy.protocol) || proxy.username || proxy.password || proxy.search || proxy.hash || !proxy.pathname.replace(/\/$/, '').endsWith('/_AMapService')) throw new Error()
    windowRef._AMapSecurityConfig = { serviceHost: proxy.href.replace(/\/$/, '') }
  } catch {
    throw mapFailure('地图安全代理地址须为 HTTP(S) 地址，并以 /_AMapService 结尾', 'MAP_CONFIG_ERROR')
  }
}

function injectSDK(config, state, windowRef, documentRef) {
  return new Promise((resolve, reject) => {
    const script = state.script = documentRef.createElement('script')
    const attempt = (attemptNumbers.get(windowRef) || 0) + 1
    attemptNumbers.set(windowRef, attempt)
    const callbackName = `__campusAMapReady_${attempt}`
    let finished = false
    let checkingPlugins = false
    const finish = error => {
      if (finished) return
      finished = true
      windowRef.clearTimeout(timeout)
      unsubscribe()
      script.onload = script.onerror = null
      // Late network callbacks must not resolve a newer loading attempt.
      windowRef[callbackName] = () => {}
      if (error) reject(error)
      else resolve(windowRef.AMap)
    }
    const unsubscribe = subscribeAMapErrors(finish, windowRef)
    const timeout = windowRef.setTimeout(() => finish(mapFailure('地图加载超时，请检查网络后重试；列表仍可正常使用', 'MAP_LOAD_TIMEOUT')), 10000)
    const ready = () => {
      if (finished) return
      const sdk = windowRef.AMap
      if (typeof sdk?.Map !== 'function') return
      if (typeof sdk.GeometryUtil?.isPointInPolygon === 'function') { finish(); return }
      if (checkingPlugins) return
      if (typeof sdk.plugin !== 'function') { finish(mapFailure('地图几何工具加载失败，请重试', 'MAP_PLUGIN_ERROR')); return }
      checkingPlugins = true
      try {
        sdk.plugin('AMap.GeometryUtil', () => {
          finish(typeof sdk.GeometryUtil?.isPointInPolygon === 'function' ? null : mapFailure('地图几何工具加载失败，请重试', 'MAP_PLUGIN_ERROR'))
        })
      } catch {
        finish(mapFailure('地图几何工具加载失败，请重试', 'MAP_PLUGIN_ERROR'))
      }
    }
    windowRef[callbackName] = ready
    const url = new URL('https://webapi.amap.com/maps')
    url.searchParams.set('v', '2.0')
    url.searchParams.set('key', config.key)
    url.searchParams.set('plugin', 'AMap.GeometryUtil')
    url.searchParams.set('callback', callbackName)
    script.src = url.href
    script.async = true
    script.onload = ready
    script.onerror = () => finish(mapFailure('地图脚本加载失败，请检查网络后重试；列表仍可正常使用', 'MAP_NETWORK_ERROR'))
    documentRef.head.appendChild(script)
  })
}

export function loadAMap(configuration = import.meta.env || {}, windowRef = window, documentRef = document) {
  clearLegacySecurityCode(windowRef)
  const cached = sdkLoads.get(windowRef)
  if (cached && !cached.invalid) return cached.promise
  if (!cached && windowRef.AMap) return Promise.resolve(windowRef.AMap)
  if (cached?.invalid) {
    cached.script?.remove()
    delete windowRef.AMap
  }
  const state = { invalid: false, script: null, promise: null }
  sdkLoads.set(windowRef, state)
  windowRef._AMapSecurityConfig = {}
  const promise = (async () => {
    const config = await mapConfiguration(configuration, windowRef)
    applySecurityConfig(config.serviceHost, windowRef)
    return await injectSDK(config, state, windowRef, documentRef)
  })().catch(error => {
    state.script?.remove()
    if (state.script) delete windowRef.AMap
    windowRef._AMapSecurityConfig = {}
    if (sdkLoads.get(windowRef) === state) sdkLoads.delete(windowRef)
    throw error
  })
  state.promise = promise
  return promise
}
