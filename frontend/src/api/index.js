import axios from 'axios'
import { clearSession, getToken } from '@/store/session'
import { apiErrorMessage } from '@/utils/http'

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

export default {
  auth: {
    login: (data) => api.post('/auth/login', data),
    register: (data) => api.post('/auth/register', data),
    me: () => api.get('/auth/me', { skipAuthRedirect: true }),
    logout: () => api.post('/auth/logout'),
    changePassword: (data) => api.put('/auth/password', data)
  },
  accounts: {
    getAll: () => api.get('/accounts'),
    create: (data) => api.post('/accounts', data),
    update: (id, data) => api.put(`/accounts/${id}`, data),
    delete: (id) => api.delete(`/accounts/${id}`)
  },
  vehicles: {
    getAll: () => api.get('/vehicles'),
    getById: (id) => api.get(`/vehicles/${id}`),
    getByNumber: (number) => api.get(`/vehicles/number/${number}`),
    getByStatus: (status) => api.get(`/vehicles/status/${status}`),
    getByArea: (area) => api.get(`/vehicles/area/${area}`),
    getStatistics: () => api.get('/vehicles/statistics'),
    getHistory: (id) => api.get(`/vehicles/${id}/history`),
    create: (data) => api.post('/vehicles', data),
    update: (id, data) => api.put(`/vehicles/${id}`, data),
    updateStatus: (id, status, reason, operator) =>
      api.put(`/vehicles/${id}/status`, null, { params: { status, reason, operator } }),
    updateLocation: (id, lat, lng) =>
      api.put(`/vehicles/${id}/location`, null, { params: { latitude: lat, longitude: lng } }),
    delete: (id) => api.delete(`/vehicles/${id}`)
  },

  workOrders: {
    getAll: () => api.get('/work-orders'),
    getById: (id) => api.get(`/work-orders/${id}`),
    getByNumber: (number) => api.get(`/work-orders/number/${number}`),
    getByStatus: (status) => api.get(`/work-orders/status/${status}`),
    getByType: (type) => api.get(`/work-orders/type/${type}`),
    getByPersonnel: (id) => api.get(`/work-orders/personnel/${id}`),
    getStatistics: () => api.get('/work-orders/statistics'),
    create: (data) => api.post('/work-orders', data),
    assign: (id, personnelId) => api.post(`/work-orders/${id}/assign`, null, { params: { personnelId } }),
    accept: (id) => api.post(`/work-orders/${id}/accept`),
    start: (id) => api.post(`/work-orders/${id}/start`),
    complete: (id, evaluation, rating) =>
      api.post(`/work-orders/${id}/complete`, null, { params: { evaluation, rating } }),
    exception: (id, reason) => api.post(`/work-orders/${id}/exception`, null, { params: { reason } }),
    cancel: (id) => api.post(`/work-orders/${id}/cancel`),
    delete: (id) => api.delete(`/work-orders/${id}`)
  },

  batteries: {
    getAll: () => api.get('/batteries'),
    getById: (id) => api.get(`/batteries/${id}`),
    getByNumber: (number) => api.get(`/batteries/number/${number}`),
    getByHealth: (status) => api.get(`/batteries/health/${status}`),
    getLowHealth: (threshold) => api.get('/batteries/low-health', { params: { threshold } }),
    getByStation: (id) => api.get(`/batteries/station/${id}`),
    getStatistics: () => api.get('/batteries/statistics'),
    create: (data) => api.post('/batteries', data),
    update: (id, data) => api.put(`/batteries/${id}`, data),
    recordCharge: (id) => api.post(`/batteries/${id}/charge-cycle`),
    swapToVehicle: (id, vehicleId) => api.post(`/batteries/${id}/swap-to-vehicle`, null, { params: { vehicleId } }),
    swapToStation: (id, stationId) => api.post(`/batteries/${id}/swap-to-station`, null, { params: { stationId } }),
    delete: (id) => api.delete(`/batteries/${id}`)
  },

  stations: {
    getAll: () => api.get('/stations'),
    getById: (id) => api.get(`/stations/${id}`),
    getByCode: (code) => api.get(`/stations/code/${code}`),
    getByStatus: (status) => api.get(`/stations/status/${status}`),
    getStatistics: (id) => api.get(`/stations/${id}/statistics`),
    create: (data) => api.post('/stations', data),
    update: (id, data) => api.put(`/stations/${id}`, data),
    updateStatus: (id, status) => api.put(`/stations/${id}/status`, null, { params: { status } }),
    delete: (id) => api.delete(`/stations/${id}`)
  },

  personnel: {
    getAll: () => api.get('/personnel'),
    getById: (id) => api.get(`/personnel/${id}`),
    getByEmployee: (number) => api.get(`/personnel/employee/${number}`),
    getByStatus: (status) => api.get(`/personnel/status/${status}`),
    getByArea: (area) => api.get(`/personnel/area/${area}`),
    getAvailable: (area) => api.get(`/personnel/available/${area}`),
    getStatistics: () => api.get('/personnel/statistics'),
    create: (data) => api.post('/personnel', data),
    update: (id, data) => api.put(`/personnel/${id}`, data),
    updateStatus: (id, status) => api.put(`/personnel/${id}/status`, null, { params: { status } }),
    delete: (id) => api.delete(`/personnel/${id}`)
  },

  geofences: {
    getAll: () => api.get('/geofences'),
    getById: (id) => api.get(`/geofences/${id}`),
    getByType: (type) => api.get(`/geofences/type/${type}`),
    search: (name) => api.get('/geofences/search', { params: { name } }),
    checkPoint: (lat, lng) => api.get('/geofences/check-point', { params: { latitude: lat, longitude: lng } }),
    checkViolation: (lat, lng) => api.get('/geofences/parking-violation', { params: { latitude: lat, longitude: lng } }),
    getStatistics: (id) => api.get(`/geofences/${id}/statistics`),
    create: (data) => api.post('/geofences', data),
    update: (id, data) => api.put(`/geofences/${id}`, data),
    delete: (id) => api.delete(`/geofences/${id}`)
  },

  violations: {
    getAll: () => api.get('/violations'),
    getById: (id) => api.get(`/violations/${id}`),
    getByNumber: (number) => api.get(`/violations/number/${number}`),
    getByStatus: (status) => api.get(`/violations/status/${status}`),
    getByType: (type) => api.get(`/violations/type/${type}`),
    getByVehicle: (id) => api.get(`/violations/vehicle/${id}`),
    getStatistics: () => api.get('/violations/statistics'),
    create: (data) => api.post('/violations', data),
    updateStatus: (id, status) => api.put(`/violations/${id}/status`, null, { params: { status } }),
    handle: (id, result, workOrderId) =>
      api.post(`/violations/${id}/handle`, null, { params: { handlingResult: result, workOrderId } }),
    delete: (id) => api.delete(`/violations/${id}`)
  },

  accidents: {
    getAll: () => api.get('/accidents'),
    getById: (id) => api.get(`/accidents/${id}`),
    getByNumber: (number) => api.get(`/accidents/number/${number}`),
    getByStatus: (status) => api.get(`/accidents/status/${status}`),
    getByVehicle: (id) => api.get(`/accidents/vehicle/${id}`),
    getStatistics: () => api.get('/accidents/statistics'),
    create: (data) => api.post('/accidents', data),
    update: (id, data) => api.put(`/accidents/${id}`, data),
    updateStatus: (id, status) => api.put(`/accidents/${id}/status`, null, { params: { status } }),
    delete: (id) => api.delete(`/accidents/${id}`)
  },

  maintenance: {
    getAll: () => api.get('/maintenance'),
    getById: (id) => api.get(`/maintenance/${id}`),
    getByVehicle: (id) => api.get(`/maintenance/vehicle/${id}`),
    getByType: (type) => api.get(`/maintenance/type/${type}`),
    getUpcoming: () => api.get('/maintenance/upcoming'),
    diagnose: (description, signal) => api.post('/maintenance/diagnose', { description }, { timeout: 75000, signal }),
    create: (data) => api.post('/maintenance', data),
    update: (id, data) => api.put(`/maintenance/${id}`, data),
    delete: (id) => api.delete(`/maintenance/${id}`),
    schedule: (vehicleId, type, date, desc) =>
      api.post('/maintenance/schedule', null, { params: { vehicleId, type, scheduledDate: date, description: desc } })
  },

  dashboard: {
    getStats: () => api.get('/dashboard/stats'),
    getAreaAnalysis: (area) => api.get(`/dashboard/area/${area}`),
    getTimeAnalysis: (start, end) => api.get('/dashboard/time-analysis', { params: { start, end } }),
    predict: (area, hours) => api.get('/dashboard/predict', { params: { area, hoursAhead: hours } })
  },

  parkingLots: {
    getAll: () => api.get('/parking-lots'),
    getById: (id) => api.get(`/parking-lots/${id}`),
    create: (data) => api.post('/parking-lots', data),
    update: (id, data) => api.put(`/parking-lots/${id}`, data),
    delete: (id) => api.delete(`/parking-lots/${id}`)
  }
}
