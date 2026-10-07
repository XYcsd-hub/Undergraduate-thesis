import { routes as accountsRoutes } from '../features/accounts/routes.js'
import { routes as dashboardRoutes } from '../features/dashboard/routes.js'
import { routes as fleetRoutes } from '../features/fleet/routes.js'
import { routes as operationsRoutes } from '../features/operations/routes.js'
import { routes as energyRoutes } from '../features/energy/routes.js'
import { routes as incidentsRoutes } from '../features/incidents/routes.js'
import { routes as maintenanceRoutes } from '../features/maintenance/routes.js'

export const routes = [...accountsRoutes, ...dashboardRoutes, ...fleetRoutes, ...operationsRoutes, ...energyRoutes, ...incidentsRoutes, ...maintenanceRoutes]
export const homePaths = Object.fromEntries(routes.filter(route => route.meta.homeFor).map(route => [route.meta.homeFor, route.path]))
export function menuFor(role) { return routes.flatMap(route => route.meta.navigation?.[role] ? [route.meta.navigation[role]] : []).sort((a,b) => a.order - b.order) }
export function titleFor(path, role) { return routes.find(route => route.path === path)?.meta.pageTitles?.[role] || '管理系统' }
