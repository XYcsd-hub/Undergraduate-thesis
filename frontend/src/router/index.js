import { createRouter, createWebHistory } from 'vue-router'
import api from '@/api'
import { currentUser, getToken, validateSession } from '@/store/session'
import { ElMessage } from 'element-plus'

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
    meta: { requiresAuth: true, role: 'admin' }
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
    meta: { requiresAuth: true, role: 'admin' }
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

router.beforeEach(async (to) => {
  const token = getToken()
  if (token && to.meta.requiresAuth) {
    try {
      await validateSession(api.auth.me, { force: to.meta.role === 'admin' })
    } catch (error) {
      if (error.response?.status !== 401) {
        currentUser.value = null
        ElMessage.error(error.message || '登录状态验证失败，请稍后重试')
      }
      return '/login'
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
