export const routes = [
{
    path: '/maintenance',
    name: 'Maintenance',
    component: () => import('../../views/Maintenance.vue'),
    meta: { requiresAuth: true, role: 'admin' , pageTitles: {"admin":"维保管理","user":"维保管理"}, navigation: {"admin":{"path":"/maintenance","icon":"Tools","title":"维保管理","order":8}} }
  }
]
