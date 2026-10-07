import api from '../../shared/http/client.js'

export const workOrdersApi = {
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
  }

export const personnelApi = {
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
  }
