import api from '../../shared/http/client.js'

export const geofencesApi = {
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
  }
