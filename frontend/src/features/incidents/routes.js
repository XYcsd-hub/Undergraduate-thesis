export const routes = [
{
    path: '/incidents',
    name: 'Incidents',
    component: () => import('../../views/Incidents.vue'),
    meta: { requiresAuth: true, role: 'admin' , pageTitles: {"admin":"安全管理","user":"安全管理"}, navigation: {"admin":{"path":"/incidents","icon":"Warning","title":"安全管理","order":7}} }
  },
{
    path: '/user-incidents',
    name: 'UserIncidents',
    component: () => import('../../views/UserIncidents.vue'),
    meta: { requiresAuth: true, role: 'user' , pageTitles: {"admin":"安全管理","user":"安全管理"}, navigation: {"user":{"path":"/user-incidents","icon":"Warning","title":"安全上报","order":4}} }
  }
]
