import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import { apiGet, apiPost } from '@/api/http'
import type { CurrentUser, LoginResponse, UserVO } from '@/types'
import { clearToken, getToken, setToken } from '@/utils/token'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(getToken())
  const user = ref<UserVO | null>(null)
  const roles = ref<string[]>([])
  const permissions = ref<string[]>([])

  const isLoggedIn = computed(() => Boolean(token.value))

  function hasPermission(code: string): boolean {
    return roles.value.includes('ADMIN') || permissions.value.includes(code)
  }

  function hasAnyPermission(codes: string[]): boolean {
    return codes.some((code) => hasPermission(code))
  }

  async function login(payload: { username: string; password: string }): Promise<LoginResponse> {
    const data = await apiPost<LoginResponse>('/auth/login', payload)
    token.value = data.token
    setToken(data.token)
    user.value = data.user
    roles.value = data.roles || []
    permissions.value = data.permissions || []
    return data
  }

  async function fetchMe(): Promise<void> {
    const data = await apiGet<CurrentUser>('/auth/me')
    user.value = data.user
    roles.value = data.roles || []
    permissions.value = data.permissions || []
  }

  async function register(payload: {
    username: string
    displayName?: string
    password: string
    confirmPassword: string
  }): Promise<UserVO> {
    return apiPost<UserVO>('/auth/register', payload)
  }

  function clearSession(): void {
    token.value = null
    user.value = null
    roles.value = []
    permissions.value = []
    clearToken()
  }

  async function logout(): Promise<void> {
    try {
      await apiPost<void>('/auth/logout')
    } catch {
      // ADR-007: logout is client-side token discard; server call is best-effort.
    } finally {
      clearSession()
    }
  }

  return {
    token,
    user,
    roles,
    permissions,
    isLoggedIn,
    hasPermission,
    hasAnyPermission,
    login,
    register,
    fetchMe,
    logout,
    clearSession,
  }
})
