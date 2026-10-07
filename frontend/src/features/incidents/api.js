import api from '../../shared/http/client.js'

export const violationsApi = {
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
  }

export const accidentsApi = {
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
  }
