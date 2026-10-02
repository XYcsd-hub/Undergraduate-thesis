import { ref } from 'vue'

const TOKEN_KEY = 'token'
const USER_KEY = 'user'

export const currentUser = ref(null)

function sanitizeUser(user) {
  const { id, username, name, role, createTime } = user || {}
  return { id, username, name, role, createTime }
}

export function getToken() {
  return localStorage.getItem(TOKEN_KEY)
}

export function saveSession(token, user) {
  if (!token || !user) throw new Error('登录响应缺少 token 或用户信息')
  const safeUser = sanitizeUser(user)
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(USER_KEY, JSON.stringify(safeUser))
  currentUser.value = safeUser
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
}

export function initializeSession() {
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
    if (!user || user.password) {
      clearSession()
      return
    }
    currentUser.value = sanitizeUser(user)
    localStorage.setItem(USER_KEY, JSON.stringify(currentUser.value))
  } catch {
    clearSession()
  }
}

initializeSession()
