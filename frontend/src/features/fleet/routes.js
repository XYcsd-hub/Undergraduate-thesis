export const routes = [
{
    path: '/vehicles',
    name: 'Vehicles',
    component: () => import('../../views/Vehicles.vue'),
    meta: { requiresAuth: true , pageTitles: {"admin":"车辆管理","user":"车辆查询"}, navigation: {"admin":{"path":"/vehicles","icon":"Van","title":"车辆管理","order":1},"user":{"path":"/vehicles","icon":"Van","title":"车辆查询","order":1}} }
  },
{
    path: '/tracking',
    name: 'Tracking',
    component: () => import('../../views/Tracking.vue'),
    meta: { requiresAuth: true , pageTitles: {"admin":"实时定位","user":"实时定位"}, navigation: {"admin":{"path":"/tracking","icon":"Location","title":"实时定位","order":2},"user":{"path":"/tracking","icon":"Location","title":"实时定位","order":2}} }
  },
{
    path: '/parking',
    name: 'Parking',
    component: () => import('../../views/Parking.vue'),
    meta: { requiresAuth: true , pageTitles: {"admin":"停放管理","user":"停车点查询"}, navigation: {"admin":{"path":"/parking","icon":"CircleCheck","title":"停放管理","order":3},"user":{"path":"/parking","icon":"CircleCheck","title":"停车点查询","order":3}} }
  }
]
