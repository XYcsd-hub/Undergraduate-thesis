<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'

import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const menuItems = computed(() => {
  const items: Array<{ index: string; label: string }> = [{ index: '/student', label: '师生端' }]
  if (auth.hasPermission('dashboard:view')) {
    items.push({ index: '/admin/dashboard', label: '运营看板' })
  }
  if (auth.hasAnyPermission(['sys:user:list', 'sys:role:list', 'sys:permission:list'])) {
    items.push({ index: '/admin/users', label: '用户与权限' })
  }
  if (
    auth.hasAnyPermission([
      'area:manage',
      'vehicle:manage',
      'vehicle:status:update',
      'battery:read',
      'battery:manage',
    ])
  ) {
    items.push({ index: '/admin/basic', label: '基础数据' })
  }
  if (
    auth.hasAnyPermission(['fault:read', 'inspection:list', 'workorder:list', 'batteryswap:list'])
  ) {
    items.push({ index: '/admin/maintenance', label: '运维管理' })
  }
  if (auth.hasAnyPermission(['dispatch:view', 'alert:list', 'dispatch:generate'])) {
    items.push({ index: '/admin/dispatch', label: '调度与监管' })
  }
  if (auth.hasPermission('audit:read')) {
    items.push({ index: '/admin/audit', label: '审计日志' })
  }
  return items
})

const activeMenu = computed(() => route.path)

async function logout() {
  try {
    await ElMessageBox.confirm('确定退出登录吗？', '提示', { type: 'warning' })
    await auth.logout()
    await router.replace('/login')
  } catch {
    // Cancelled by the user.
  }
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="220px" class="layout__aside">
      <div class="layout__brand">校园电动车运维调度</div>
      <el-menu :default-active="activeMenu" router class="layout__menu">
        <el-menu-item v-for="item in menuItems" :key="item.index" :index="item.index">
          {{ item.label }}
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="layout__header">
        <span class="layout__title">{{
          route.meta.title || '校园共享电动车运维调度管理系统'
        }}</span>
        <div class="layout__user">
          <span>{{ auth.user?.displayName || auth.user?.username }}</span>
          <el-tag size="small" type="info">{{ auth.roles.join(' / ') }}</el-tag>
          <el-button link type="primary" @click="logout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="layout__main">
        <RouterView />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  min-height: 100vh;
}

.layout__aside {
  background: #ffffff;
  border-right: 1px solid #e4e7ed;
}

.layout__brand {
  padding: 20px 16px;
  font-size: 16px;
  font-weight: 600;
  color: #303133;
  border-bottom: 1px solid #e4e7ed;
}

.layout__menu {
  border-right: none;
}

.layout__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #ffffff;
  border-bottom: 1px solid #e4e7ed;
}

.layout__title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.layout__user {
  display: flex;
  align-items: center;
  gap: 12px;
  color: #606266;
}

.layout__main {
  background: #f5f7fa;
}

@media (max-width: 760px) {
  .layout {
    flex-direction: column;
  }

  .layout__aside {
    width: 100% !important;
    border-right: none;
    border-bottom: 1px solid #e4e7ed;
  }

  .layout__header {
    flex-direction: column;
    align-items: flex-start;
    height: auto;
    padding: 12px 16px;
    gap: 8px;
  }
}
</style>
