import api from '../../shared/http/client.js'

export const dashboardApi = {
    getStats: () => api.get('/dashboard/stats'),
    getAreaAnalysis: (area) => api.get(`/dashboard/area/${area}`),
    getTimeAnalysis: (start, end) => api.get('/dashboard/time-analysis', { params: { start, end } }),
    predict: (area, hours) => api.get('/dashboard/predict', { params: { area, hoursAhead: hours } })
  }
