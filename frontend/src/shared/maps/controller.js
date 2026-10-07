// The view lifetime owns polling/charts. Each map attempt gets a separate
// lifetime so retrying removes the previous SDK listeners, timers and maps.
export function createMapController({ state, lifetime, makeLifetime, load, subscribe, watch, cleanup }) {
  let current = null
  let disposed = false
  const valid = run => !disposed && lifetime.active && current === run && run?.active

  function stop(run) {
    if (!run?.active) return
    run.active = false
    try { run.lifetime.dispose() } catch { /* Continue cleanup after a partially initialized SDK. */ }
    try { cleanup() } catch { /* A cleanup error must not turn the fallback UI into a page error. */ }
  }

  function errorState(error, phase) {
    const message = typeof error === 'string' ? error : error?.message || ''
    const code = typeof error === 'string' ? '' : error?.code || ''
    const transport = /TIMEOUT|NETWORK/i.test(code)
    const configuration = !transport && (/NOT_CONFIGURED|CONFIG_ERROR|AUTH_ERROR|INVALID_USER|USERKEY|SCODE/i.test(code) || /未配置|安全代理地址|配置验证|鉴权|域名|Key|密钥/i.test(message))
    if (configuration) return { phase: 'error', kind: 'configuration', message: message || '地图配置验证失败，请联系管理员检查地图配置；列表数据仍可正常查看。' }
    if (phase === 'render') return { phase: 'error', kind: 'render', message: '地图显示失败，请重试加载地图；列表数据仍可正常查看。' }
    return { phase: 'error', kind: 'network', message: message || '地图服务连接失败，请检查网络后重试；列表数据仍可正常查看。' }
  }

  function fail(error, phase, run = current) {
    if (!valid(run)) return
    state.value = errorState(error, phase)
    stop(run)
  }

  function render(action) {
    if (!valid(current) || state.value.phase !== 'ready') return
    try { return action() } catch (error) { fail(error, 'render') }
  }

  function ready(run) {
    if (valid(run) && run.initialized && run.pending.size === 0) state.value = { phase: 'ready', kind: '', message: '' }
  }

  function track(map, draw) {
    const run = current
    if (!valid(run)) return
    run.pending.add(map)
    run.count++
    watch(map, run.lifetime, error => fail(error, 'runtime', run))
    let completed = false
    run.lifetime.listen(map, 'complete', () => {
      if (!valid(run) || completed) return
      completed = true
      try {
        draw()
        run.pending.delete(map)
        ready(run)
      } catch (error) { fail(error, 'render', run) }
    })
  }

  function listen(target, event, callback) {
    const run = current
    if (!valid(run)) return
    return run.lifetime.listen(target, event, (...args) => {
      if (!valid(run)) return
      try { callback(...args) } catch (error) { fail(error, 'render', run) }
    })
  }

  function start(initialize) {
    if (disposed || !lifetime.active) return Promise.resolve(false)
    if (current?.active && state.value.phase === 'loading') return current.promise
    if (current?.active) stop(current)
    // The previous attempt may already have failed and been cleaned up.
    const run = { active: true, lifetime: makeLifetime(), pending: new Set(), count: 0, initialized: false }
    current = run
    state.value = { phase: 'loading', kind: 'loading', message: '' }
    run.promise = (async () => {
      let phase = 'load'
      try {
        const unsubscribe = subscribe(error => fail(error, 'runtime', run))
        if (!valid(run)) { unsubscribe(); return false }
        run.lifetime.cleanup(unsubscribe)
        const sdk = await load()
        if (!valid(run)) return false
        phase = 'render'
        await initialize(sdk)
        if (!valid(run)) return false
        if (!run.count) throw new Error('地图容器未准备好')
        run.initialized = true
        ready(run)
        return true
      } catch (error) {
        fail(error, phase, run)
        return false
      }
    })()
    return run.promise
  }

  function dispose() {
    if (disposed) return
    disposed = true
    if (current?.active) stop(current)
  }

  lifetime.cleanup(dispose)
  return { start, track, listen, render, dispose }
}

export function safelyRemoveMarkers(markers, remove) {
  for (const marker of markers) {
    try { remove([marker]) } catch { /* Continue removing the remaining SDK objects. */ }
  }
}

export function safelyDestroyMap(map) {
  try { map?.destroy() } catch { /* A partly initialized SDK must not block view cleanup. */ }
}
