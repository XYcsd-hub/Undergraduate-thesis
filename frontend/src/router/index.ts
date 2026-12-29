import { createRouter, createWebHistory } from 'vue-router'

import AppLayout from '@/layouts/AppLayout.vue'
import { useAuthStore } from '@/stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    public?: boolean
    permission?: string | string[]
    title?: string
  }
}

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/LoginView.vue'),
      meta: { public: true, title: '登录' },
    },
    {
      path: '/',
      name: 'home',
      component: () => import('@/views/HomeView.vue'),
      meta: { title: '首页' },
    },
    {
      path: '/student',
      component: AppLayout,
      children: [
        {
          path: '',
          name: 'student',
          component: () => import('@/views/StudentView.vue'),
          meta: { title: '师生端' },
        },
      ],
    },
    {
      path: '/admin',
      component: AppLayout,
      children: [
        {
          path: 'dashboard',
          name: 'admin-dashboard',
          component: () => import('@/views/DashboardView.vue'),
          meta: { permission: 'dashboard:view', title: '运营看板' },
        },
        {
          path: 'users',
          name: 'admin-users',
          component: () => import('@/views/UserAdminView.vue'),
          meta: {
            permission: ['sys:user:list', 'sys:role:list', 'sys:permission:list'],
            title: '用户与权限',
          },
        },
        {
          path: 'basic',
          name: 'admin-basic',
          component: () => import('@/views/BasicDataView.vue'),
          meta: {
            permission: [
              'area:manage',
              'vehicle:manage',
              'vehicle:status:update',
              'battery:read',
              'battery:manage',
            ],
            title: '基础数据',
          },
        },
        {
          path: 'maintenance',
          name: 'admin-maintenance',
          component: () => import('@/views/MaintenanceView.vue'),
          meta: {
            permission: ['fault:read', 'inspection:list', 'workorder:list', 'batteryswap:list'],
            title: '运维管理',
          },
        },
        {
          path: 'dispatch',
          name: 'admin-dispatch',
          component: () => import('@/views/DispatchView.vue'),
          meta: {
            permission: ['dispatch:view', 'alert:list', 'dispatch:generate'],
            title: '调度与安全监管',
          },
        },
        {
          path: 'audit',
          name: 'admin-audit',
          component: () => import('@/views/AuditLogView.vue'),
          meta: {
            permission: 'audit:read',
            title: '审计日志',
          },
        },
      ],
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    if (to.path === '/login' && auth.isLoggedIn) {
      return '/'
    }
    return true
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!auth.user) {
    try {
      await auth.fetchMe()
    } catch {
      auth.clearSession()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }
  const required = to.meta.permission
  if (required) {
    const permissions = Array.isArray(required) ? required : [required]
    if (!auth.hasAnyPermission(permissions)) {
      return '/'
    }
  }
  return true
})

export default router
