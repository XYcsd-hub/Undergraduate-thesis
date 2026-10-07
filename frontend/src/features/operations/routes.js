export const routes = [
{
    path: '/workorders',
    name: 'WorkOrders',
    component: () => import('../../views/WorkOrders.vue'),
    meta: { requiresAuth: true, role: 'admin' , pageTitles: {"admin":"运维工单","user":"工单管理"}, navigation: {"admin":{"path":"/workorders","icon":"Document","title":"运维工单","order":5}} }
  },
{
    path: '/personnel',
    name: 'Personnel',
    component: () => import('../../views/Personnel.vue'),
    meta: { requiresAuth: true, role: 'admin' , pageTitles: {"admin":"运维人员","user":"运维人员"}, navigation: {"admin":{"path":"/personnel","icon":"User","title":"运维人员","order":6}} }
  }
]
