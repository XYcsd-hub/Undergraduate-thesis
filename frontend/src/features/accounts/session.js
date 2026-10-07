import { ref } from 'vue'

const TOKEN_KEY = 'token'
const USER_KEY = 'user'

export const currentUser = ref(null)
let validatedToken = null
let validatedAt = 0
let pendingValidation = null
const VALIDATION_INTERVAL = 30000

function sanitizeUser(user) {
  if (!user || !['admin', 'user'].includes(user.role) || !user.id || typeof user.username !== 'string') throw new Error('用户信息无效，请重新登录')
  const { id, username, name, role, createTime } = user || {}
  return { id, username, name, role, createTime }
}

export function getToken() {
  return typeof localStorage === 'undefined' ? null : localStorage.getItem(TOKEN_KEY)
}

export function saveSession(token, user) {
  if (!token || !user) throw new Error('登录响应缺少 token 或用户信息')
  const safeUser = sanitizeUser(user)
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(USER_KEY, JSON.stringify(safeUser))
  currentUser.value = safeUser
  validatedToken = null
  validatedAt = 0
}

export function setCurrentUser(user) {
  if (!user) return clearSession()
  const safeUser = sanitizeUser(user)
  localStorage.setItem(USER_KEY, JSON.stringify(safeUser))
  currentUser.value = safeUser
}

export function clearSession() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
  localStorage.removeItem('users')
  localStorage.removeItem('ev_management_data')
  currentUser.value = null
  validatedToken = null
  validatedAt = 0
}

export function initializeSession() {
  if (typeof localStorage === 'undefined') return
  // Clear artifacts from the former browser-based demo account system.
  localStorage.removeItem('users')
  localStorage.removeItem('ev_management_data')
  const token = getToken()
  if (!token || token.startsWith('mock-token')) {
    clearSession()
    return
  }
  try {
    const user = JSON.parse(localStorage.getItem(USER_KEY) || 'null')
    if (!user || user.password || user.passwordHash) {
      clearSession()
      return
    }
    currentUser.value = sanitizeUser(user)
    localStorage.setItem(USER_KEY, JSON.stringify(currentUser.value))
  } catch {
    clearSession()
  }
}

export async function validateSession(fetchUser, { force = false } = {}) {
  const token = getToken()
  if (!token) return null
  if (!force && token === validatedToken && currentUser.value && Date.now() - validatedAt < VALIDATION_INTERVAL) return currentUser.value
  if (pendingValidation?.token === token) return pendingValidation.promise
  const validation = { token, promise: null }
  pendingValidation = validation
  const promise = (async () => {
    try {
      const response = await fetchUser()
      // A response for a logged-out or replaced token must not restore its user.
      if (getToken() !== token) return null
      setCurrentUser(response.data)
      validatedToken = token
      validatedAt = Date.now()
      return currentUser.value
    } catch (error) {
      if (getToken() === token && error.response?.status === 401) clearSession()
      throw error
    } finally {
      if (pendingValidation === validation) pendingValidation = null
    }
  })()
  validation.promise = promise
  return promise
}

initializeSession()
