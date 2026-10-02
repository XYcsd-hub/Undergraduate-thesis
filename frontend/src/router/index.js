import { createRouter, createWebHistory } from 'vue-router'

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

router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('token')
  const userStr = localStorage.getItem('user')

  // 如果没有 token，重定向到登录页
  if (!token && to.path !== '/login') {
    return next('/login')
  }

  // 如果有 token 且访问登录页，重定向到首页
  if (token && to.path === '/login') {
    return next('/')
  }

  // 检查角色权限
  if (to.meta.role && userStr) {
    const user = JSON.parse(userStr)
    if (to.meta.role !== user.role) {
      // 角色不匹配，重定向到首页
      return next('/')
    }
  }

  // 允许访问
  next()
})

export default router
