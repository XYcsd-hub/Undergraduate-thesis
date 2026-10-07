import axios from 'axios'
import { apiErrorMessage } from './errors.js'

let sessionAdapter = { getToken: () => null, clearSession: () => {} }
export function configureSessionAdapter(adapter) { sessionAdapter = adapter }
const getToken = () => sessionAdapter.getToken()
const clearSession = () => sessionAdapter.clearSession()

const api = axios.create({
  baseURL: '/api',
  timeout: 10000,
  headers: { 'Content-Type': 'application/json' }
})

api.interceptors.response.use(
  response => {
    const body = response.data
    if (body && body.success === false) {
      const error = new Error(body.message || '请求失败')
      error.response = response
      return Promise.reject(error)
    }
    return body
  },
  error => {
    error.message = apiErrorMessage(error)
    const authFormRequest = /\/auth\/(login|register)$/.test(error.config?.url || '')
    const requestToken = error.config?.headers?.Authorization
    if (error.response?.status === 401 && !authFormRequest && requestToken === `Bearer ${getToken()}`) {
      clearSession()
      if (!error.config?.skipAuthRedirect && window.location.pathname !== '/login') window.location.assign('/login')
    }
    return Promise.reject(error)
  }
)

api.interceptors.request.use(config => {
  const token = getToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})


export default api
