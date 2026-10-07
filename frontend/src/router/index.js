import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '@/features/accounts/api'
import { createAuthorizationGuard } from '@/features/accounts/routeGuard'
import { routes, homePaths } from '@/app/navigation'

const router = createRouter({ history: createWebHistory(), routes })
router.beforeEach(createAuthorizationGuard({ fetchUser: authApi.me, notifyFailure: message => ElMessage.error(message), homes: homePaths }))
export default router
