// Temporary view cache only. Durable business state lives in the backend database.
let cache = {}

export const storage = {
  load() {
    return { ...cache }
  },
  save(partial) {
    cache = { ...cache, ...partial }
  },
  clear() {
    cache = {}
  }
}
