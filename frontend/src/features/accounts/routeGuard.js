import { currentUser, getToken, validateSession } from './session.js'

export function createAuthorizationGuard({ fetchUser, notifyFailure, homes, loginPath = '/login' }) {
  const homeFor = role => homes[role] || homes.user
  return async to => {
  const token = getToken()
  if (token && to.meta.requiresAuth) {
    try {
      await validateSession(fetchUser, { force: to.meta.role === 'admin' })
    } catch (error) {
      if (error.response?.status !== 401) {
        currentUser.value = null
        notifyFailure(error.message || '登录状态验证失败，请稍后重试')
      }
      return loginPath
    }
  }

  if (!getToken() && to.path !== loginPath) return loginPath
  const user = currentUser.value
  if (to.path === loginPath && user) return homeFor(user.role)
  if (user && to.meta.role && to.meta.role !== user.role) {
    return homeFor(user.role)
  }
  if (user?.role === 'user' && to.path === homes.admin) return homes.user
  if (user?.role === 'admin' && to.path === homes.user) return homes.admin
  return true
  }
}
