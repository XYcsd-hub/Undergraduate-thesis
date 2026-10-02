import { createRouter, createWebHistory } from 'vue-router'
import api from '@/api'
import { clearSession, currentUser, getToken, setCurrentUser } from '@/store/session'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('../views/Login.vue')
  },
  {
    path: '/',
    name: 'Dashboard',
    component: () => import('../views/Dashboard.vue'),
    meta: { requiresAuth: true }
  },
  {
    path: '/vehicles',
    name: 'Vehicles',
    component: () => import('../views/Vehicles.vue'),
    meta: { requiresAuth: true }
  },
  {
    path: '/tracking',
    name: 'Tracking',
    component: () => import('../views/Tracking.vue'),
    meta: { requiresAuth: true }
  },
  {
    path: '/parking',
    name: 'Parking',
    component: () => import('../views/Parking.vue'),
    meta: { requiresAuth: true }
  },
  {
    path: '/workorders',
    name: 'WorkOrders',
    component: () => import('../views/WorkOrders.vue'),
    meta: { requiresAuth: true }
  },
  {
    path: '/personnel',
    name: 'Personnel',
    component: () => import('../views/Personnel.vue'),
    meta: { requiresAuth: true, role: 'admin' }
  },
  {
    path: '/stations',
    name: 'Stations',
    component: () => import('../views/Stations.vue'),
    meta: { requiresAuth: true, role: 'admin' }
  },
  {
    path: '/incidents',
    name: 'Incidents',
    component: () => import('../views/Incidents.vue'),
    meta: { requiresAuth: true, role: 'admin' }
  },
  {
    path: '/maintenance',
    name: 'Maintenance',
    component: () => import('../views/Maintenance.vue'),
    meta: { requiresAuth: true, role: 'admin' }
  },
  {
    path: '/accounts',
    name: 'Accounts',
    component: () => import('../views/Accounts.vue'),
    meta: { requiresAuth: true, role: 'admin' }
  },
  {
    path: '/user-dashboard',
    name: 'UserDashboard',
    component: () => import('../views/UserDashboard.vue'),
    meta: { requiresAuth: true, role: 'user' }
  },
  {
    path: '/user-incidents',
    name: 'UserIncidents',
    component: () => import('../views/UserIncidents.vue'),
    meta: { requiresAuth: true, role: 'user' }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

let sessionValidated = false

router.beforeEach(async (to) => {
  const token = getToken()
  if (token && !sessionValidated) {
    try {
      const response = await api.auth.me()
      setCurrentUser(response.data)
      sessionValidated = true
    } catch {
      clearSession()
      sessionValidated = true
      return to.path === '/login' ? true : '/login'
    }
  }

  if (!getToken() && to.path !== '/login') return '/login'
  const user = currentUser.value
  if (to.path === '/login' && user) return user.role === 'admin' ? '/' : '/user-dashboard'
  if (user && to.meta.role && to.meta.role !== user.role) {
    return user.role === 'admin' ? '/' : '/user-dashboard'
  }
  if (user?.role === 'user' && to.path === '/') return '/user-dashboard'
  if (user?.role === 'admin' && to.path === '/user-dashboard') return '/'
  return true
})

export default router
