import api from '../../shared/http/client.js'

export const authApi = {
    login: (data) => api.post('/auth/login', data),
    register: (data) => api.post('/auth/register', data),
    me: () => api.get('/auth/me', { skipAuthRedirect: true }),
    logout: () => api.post('/auth/logout'),
    changePassword: (data) => api.put('/auth/password', data)
  }

export const accountsApi = {
    getAll: () => api.get('/accounts'),
    create: (data) => api.post('/accounts', data),
    update: (id, data) => api.put(`/accounts/${id}`, data),
    delete: (id) => api.delete(`/accounts/${id}`)
  }
