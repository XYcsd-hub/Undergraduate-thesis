import api from '../../shared/http/client.js'

export const vehiclesApi = {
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
  }

export const parkingLotsApi = {
    getAll: () => api.get('/parking-lots'),
    getById: (id) => api.get(`/parking-lots/${id}`),
    create: (data) => api.post('/parking-lots', data),
    update: (id, data) => api.put(`/parking-lots/${id}`, data),
    delete: (id) => api.delete(`/parking-lots/${id}`)
  }
