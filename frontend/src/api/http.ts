import axios from 'axios'

import type { ApiResponse } from '@/types'
import { clearToken, getToken } from '@/utils/token'

/**
 * Shared Axios instance for backend REST calls.
 */
export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api/v1',
  timeout: 10000,
})

http.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => response,
  async (error: unknown) => {
    if (
      axios.isAxiosError(error) &&
      error.response?.data instanceof Blob &&
      (error.response.data.type || '').includes('json')
    ) {
      try {
        const text = await error.response.data.text()
        error.response.data = JSON.parse(text) as unknown
      } catch {
        // Keep original Blob when the error body is not JSON.
      }
    }
    if (
      axios.isAxiosError(error) &&
      error.response?.status === 401 &&
      !String(error.config?.url).includes('/auth/login')
    ) {
      clearToken()
      if (!window.location.pathname.endsWith('/login')) {
        window.location.href = '/login'
      }
    }
    return Promise.reject(error)
  },
)

export async function apiGet<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const response = await http.get<ApiResponse<T>>(url, { params })
  return response.data.data
}

export async function apiPost<T>(url: string, body?: unknown): Promise<T> {
  const response = await http.post<ApiResponse<T>>(url, body)
  return response.data.data
}

export async function apiPut<T>(url: string, body?: unknown): Promise<T> {
  const response = await http.put<ApiResponse<T>>(url, body)
  return response.data.data
}

export async function apiUpload<T>(url: string, file: File): Promise<T> {
  const formData = new FormData()
  formData.append('file', file)
  const response = await http.post<ApiResponse<T>>(url, formData)
  return response.data.data
}

export async function apiDownload(path: string): Promise<Blob> {
  const response = await http.get<Blob>(path, { responseType: 'blob' })
  return response.data
}

interface ErrorPayload {
  code?: number
  message?: string
  details?: Record<string, unknown> | string | null
  requestId?: string
}

export function getErrorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const response = error.response
    const payload = response?.data as ErrorPayload | undefined
    if (payload && typeof payload === 'object' && typeof payload.message === 'string') {
      let message = payload.message.trim() || '请求失败'
      const detailsText = formatErrorDetails(payload.details)
      if (detailsText && !message.includes(detailsText)) {
        message += `（${detailsText}）`
      }
      if (payload.code && !message.includes('请求 ID')) {
        message += `（错误码：${payload.code}${payload.requestId ? `，请求 ID：${payload.requestId}` : ''}）`
      }
      return message
    }
    if (error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT') {
      return `请求超时（${error.message || '超过等待时间'}），请稍后重试`
    }
    if (!response) {
      return `无法连接服务器，请检查网络或后端服务是否启动（${error.message || '网络错误'}）`
    }
    const statusText = response.statusText ? ` ${response.statusText}` : ''
    return `请求失败（HTTP ${response.status}${statusText}），服务器未返回错误详情`
  }
  if (error instanceof Error && error.message) {
    return error.message
  }
  return '发生未知错误，请稍后重试'
}

function formatErrorDetails(details: ErrorPayload['details']): string {
  if (!details) {
    return ''
  }
  if (typeof details === 'string') {
    return details.trim()
  }
  const entries = Object.entries(details)
    .filter(([, value]) => value != null && String(value).trim() !== '')
    .map(([key, value]) => `${key}：${String(value)}`)
  return entries.join('；')
}
