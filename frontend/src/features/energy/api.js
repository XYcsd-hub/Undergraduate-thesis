import api from '../../shared/http/client.js'

export const batteriesApi = {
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
  }

export const stationsApi = {
    getAll: () => api.get('/stations'),
    getById: (id) => api.get(`/stations/${id}`),
    getByCode: (code) => api.get(`/stations/code/${code}`),
    getByStatus: (status) => api.get(`/stations/status/${status}`),
    getStatistics: (id) => api.get(`/stations/${id}/statistics`),
    create: (data) => api.post('/stations', data),
    update: (id, data) => api.put(`/stations/${id}`, data),
    updateStatus: (id, status) => api.put(`/stations/${id}/status`, null, { params: { status } }),
    delete: (id) => api.delete(`/stations/${id}`)
  }
