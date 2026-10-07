export const routes = [
{
    path: '/login',
    name: 'Login',
    component: () => import('../../views/Login.vue')
  , meta: { pageTitles: {}, navigation: {} } },
{
    path: '/accounts',
    name: 'Accounts',
    component: () => import('../../views/Accounts.vue'),
    meta: { requiresAuth: true, role: 'admin' , pageTitles: {}, navigation: {"admin":{"path":"/accounts","icon":"UserFilled","title":"账号管理","order":9}} }
  }
]
