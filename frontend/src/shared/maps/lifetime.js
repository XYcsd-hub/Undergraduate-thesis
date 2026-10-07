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
