export const routes = [
{
    path: '/',
    name: 'Dashboard',
    component: () => import('../../views/Dashboard.vue'),
    meta: { requiresAuth: true, role: 'admin' , pageTitles: {"admin":"数据大屏","user":"数据概览"}, navigation: {"admin":{"path":"/","icon":"DataAnalysis","title":"数据大屏","order":0},"user":{"path":"/","icon":"DataAnalysis","title":"数据概览","order":0}}, homeFor: "admin" }
  },
{
    path: '/user-dashboard',
    name: 'UserDashboard',
    component: () => import('../../views/UserDashboard.vue'),
    meta: { requiresAuth: true, role: 'user' , pageTitles: {}, navigation: {}, homeFor: "user" }
  }
]
