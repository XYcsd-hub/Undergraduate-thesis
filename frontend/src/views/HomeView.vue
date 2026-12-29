<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'

import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

onMounted(async () => {
  let target = '/student'
  if (auth.hasPermission('dashboard:view') || auth.roles.includes('ADMIN')) {
    target = '/admin/dashboard'
  } else if (auth.hasAnyPermission(['sys:user:list', 'sys:role:list', 'sys:permission:list'])) {
    target = '/admin/users'
  } else if (
    auth.hasAnyPermission([
      'area:manage',
      'vehicle:manage',
      'vehicle:status:update',
      'battery:read',
      'battery:manage',
    ])
  ) {
    target = '/admin/basic'
  } else if (
    auth.hasAnyPermission(['fault:read', 'inspection:list', 'workorder:list', 'batteryswap:list'])
  ) {
    target = '/admin/maintenance'
  } else if (auth.hasAnyPermission(['dispatch:view', 'alert:list', 'dispatch:generate'])) {
    target = '/admin/dispatch'
  }
  await router.replace(target)
})
</script>

<template>
  <div class="home-redirect">正在进入系统...</div>
</template>

<style scoped>
.home-redirect {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #909399;
}
</style>
