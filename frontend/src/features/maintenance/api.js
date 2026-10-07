import api from '../../shared/http/client.js'

export const maintenanceApi = {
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
  }
