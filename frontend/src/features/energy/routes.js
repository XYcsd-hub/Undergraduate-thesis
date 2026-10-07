export const routes = [
{
    path: '/stations',
    name: 'Stations',
    component: () => import('../../views/Stations.vue'),
    meta: { requiresAuth: true, role: 'admin' , pageTitles: {"admin":"换电站","user":"换电站"}, navigation: {"admin":{"path":"/stations","icon":"OfficeBuilding","title":"换电站","order":4}} }
  }
]
