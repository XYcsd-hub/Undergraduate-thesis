<template>
  <div id="app" class="app-container">
    <router-view v-if="route.path === '/login'" />
    <el-container v-else-if="isAdmin" class="admin-layout">
      <el-header height="60px" class="top-header">
        <div class="logo">
          <h3>学校共享电动车管理系统</h3>
        </div>
        <el-menu
          :default-active="currentRoute"
          class="top-menu"
          mode="horizontal"
          :ellipsis="true"
          background-color="#304156"
          text-color="#bfcbd9"
          active-text-color="#409EFF"
          @select="handleMenuSelect">
          <el-menu-item index="/">
            <el-icon><DataAnalysis /></el-icon>
            <span>数据大屏</span>
          </el-menu-item>
          <el-menu-item index="/vehicles">
            <el-icon><Van /></el-icon>
            <span>车辆管理</span>
          </el-menu-item>
          <el-menu-item index="/tracking">
            <el-icon><Location /></el-icon>
            <span>实时定位</span>
          </el-menu-item>
          <el-menu-item index="/parking">
            <el-icon><CircleCheck /></el-icon>
            <span>停放管理</span>
          </el-menu-item>
          <el-menu-item index="/stations">
            <el-icon><OfficeBuilding /></el-icon>
            <span>换电站</span>
          </el-menu-item>
          <el-menu-item index="/workorders">
            <el-icon><Document /></el-icon>
            <span>运维工单</span>
          </el-menu-item>
          <el-menu-item index="/personnel">
            <el-icon><User /></el-icon>
            <span>运维人员</span>
          </el-menu-item>
          <el-menu-item index="/incidents">
            <el-icon><Warning /></el-icon>
            <span>安全管理</span>
          </el-menu-item>
          <el-menu-item index="/maintenance">
            <el-icon><Tools /></el-icon>
            <span>维保管理</span>
          </el-menu-item>
          <el-menu-item index="/accounts">
            <el-icon><UserFilled /></el-icon>
            <span>账号管理</span>
          </el-menu-item>
        </el-menu>
        <div class="header-actions">
          <el-dropdown @command="handleCommand">
            <span class="user-info">
              <el-icon><User /></el-icon>
              <span>{{ username }}</span>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="changePassword">修改密码</el-dropdown-item>
                <el-dropdown-item command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>
      <el-main>
        <router-view :key="$route.path" />
      </el-main>
    </el-container>

    <el-container v-else class="user-layout">
      <el-aside width="220px" class="user-sidebar">
        <div class="user-logo">
          <div class="logo-icon">
            <el-icon :size="36"><Van /></el-icon>
          </div>
          <h3>校园出行助手</h3>
          <p class="logo-subtitle">Campus EV Assistant</p>
        </div>
        <el-menu
          :default-active="currentRoute"
          class="user-side-menu"
          mode="vertical"
          background-color="#fff"
          text-color="#606266"
          active-text-color="#409EFF"
          :collapse="false"
          @select="handleMenuSelect">
          <el-menu-item index="/">
            <el-icon><DataAnalysis /></el-icon>
            <span>数据概览</span>
          </el-menu-item>
          <el-menu-item index="/vehicles">
            <el-icon><Van /></el-icon>
            <span>车辆查询</span>
          </el-menu-item>
          <el-menu-item index="/tracking">
            <el-icon><Location /></el-icon>
            <span>实时定位</span>
          </el-menu-item>
          <el-menu-item index="/parking">
            <el-icon><CircleCheck /></el-icon>
            <span>停车点查询</span>
          </el-menu-item>
          <el-menu-item index="/user-incidents">
            <el-icon><Warning /></el-icon>
            <span>安全上报</span>
          </el-menu-item>
        </el-menu>
        <div class="sidebar-footer">
          <el-dropdown @command="handleCommand">
            <div class="user-profile">
              <div class="avatar">
                <el-icon><User /></el-icon>
              </div>
              <div class="profile-info">
                <span class="name">{{ username }}</span>
                <span class="role">使用者</span>
              </div>
              <el-icon class="arrow"><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="changePassword">修改密码</el-dropdown-item>
                <el-dropdown-item command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-aside>
      <el-container>
        <el-header height="60px" class="user-header">
          <div class="header-title">
            <h2>{{ pageTitle }}</h2>
          </div>
          <div class="header-tools">
            <el-button :icon="Refresh" circle @click="refreshPage" title="刷新页面" />
          </div>
        </el-header>
        <el-main class="user-main">
          <router-view :key="$route.path" />
        </el-main>
      </el-container>
    </el-container>

    <!-- 修改密码对话框 -->
    <el-dialog v-model="passwordDialogVisible" title="修改密码" width="400px">
      <el-form :model="passwordForm" :rules="passwordRules" ref="passwordFormRef" label-width="80px">
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="passwordForm.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="passwordForm.newPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="passwordForm.confirmPassword" type="password" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="changingPassword" :disabled="changingPassword" @click="handleChangePassword">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import api from '@/api'
import { clearSession, currentUser, validateSession } from '@/store/session'
import {
  DataAnalysis,
  Van,
  Location,
  CircleCheck,
  Document,
  User,
  Warning,
  Tools,
  UserFilled,
  OfficeBuilding,
  Refresh,
  ArrowDown
} from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()

const user = currentUser
const passwordDialogVisible = ref(false)
const passwordFormRef = ref(null)
const changingPassword = ref(false)
const passwordForm = ref({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const validateConfirmPassword = (rule, value, callback) => {
  if (value !== passwordForm.value.newPassword) {
    callback(new Error('两次输入的密码不一致'))
  } else {
    callback()
  }
}

const passwordRules = ref({
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, message: '密码长度不能少于6位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请确认新密码', trigger: 'blur' },
    { validator: validateConfirmPassword, trigger: 'blur' }
  ]
})

const isAdmin = computed(() => user.value?.role === 'admin')
const username = computed(() => user.value?.name || user.value?.username || 'Admin')

const pageTitle = computed(() => {
  const titles = {
    '/': isAdmin.value ? '数据大屏' : '数据概览',
    '/vehicles': isAdmin.value ? '车辆管理' : '车辆查询',
    '/tracking': '实时定位',
    '/parking': isAdmin.value ? '停放管理' : '停车点查询',
    '/workorders': isAdmin.value ? '运维工单' : '工单管理',
    '/user-incidents': '安全管理',
    '/personnel': '运维人员',
    '/stations': '换电站',
    '/incidents': '安全管理',
    '/maintenance': '维保管理'
  }
  return titles[route.path] || '管理系统'
})

const refreshPage = () => {
  window.location.reload()
}

const currentRoute = computed(() => route.path)

const handleMenuSelect = (index) => {
  if (route.path !== index) router.push(index)
}

const handleCommand = async (command) => {
  if (command === 'changePassword') {
    passwordDialogVisible.value = true
  } else if (command === 'logout') {
    try {
      await api.auth.logout()
    } catch (error) {
      ElMessage.error(error.response?.data?.message || error.message || '退出失败')
    } finally {
      clearSession()
      await router.push('/login')
    }
  }
}

const handleChangePassword = async () => {
  if (!passwordFormRef.value || changingPassword.value) return
  
  try {
    await passwordFormRef.value.validate()
    changingPassword.value = true
    await api.auth.changePassword({ oldPassword: passwordForm.value.oldPassword, newPassword: passwordForm.value.newPassword })
    ElMessage.success('密码修改成功')
    passwordDialogVisible.value = false
  } catch (error) {
    if (error !== false) ElMessage.error(error.response?.data?.message || error.message || '密码修改失败')
  } finally {
    changingPassword.value = false
    passwordForm.value = { oldPassword: '', newPassword: '', confirmPassword: '' }
  }
}

const revalidateOnFocus = async () => {
  if (route.path === '/login') return
  try {
    await validateSession(api.auth.me)
    const role = currentUser.value?.role
    if (role && route.meta.role && role !== route.meta.role) await router.replace(role === 'admin' ? '/' : '/user-dashboard')
  } catch (error) {
    if (error.response?.status === 401) await router.replace('/login')
  }
}
onMounted(() => window.addEventListener('focus', revalidateOnFocus))
onUnmounted(() => window.removeEventListener('focus', revalidateOnFocus))
</script>

<style>
.app-container {
  height: 100vh;
}

.admin-layout {
  height: 100vh;
}

.top-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #304156;
  padding: 0;
}

.logo {
  height: 100%;
  display: flex;
  align-items: center;
  padding: 0 30px;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border-right: 1px solid rgba(255,255,255,0.1);
}

.logo h3 {
  color: #fff;
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 1px;
  text-shadow: 0 2px 4px rgba(0,0,0,0.2);
  white-space: nowrap;
}

.top-menu {
  flex: 1;
  border-bottom: none;
  overflow-x: auto;
  overflow-y: hidden;
}

.top-menu.el-menu--horizontal {
  border-bottom: none;
}

.top-menu .el-menu-item {
  height: 60px;
  line-height: 60px;
  white-space: nowrap;
}

.top-menu .el-menu--horizontal > .el-menu-item {
  display: inline-flex;
  float: none;
}

.header-actions {
  padding: 0 20px;
}

.user-info {
  color: #fff;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 5px;
}

.admin-layout .el-main {
  background-color: #f0f2f5;
  padding: 20px;
  height: calc(100vh - 60px);
  overflow-y: auto;
}

.user-layout {
  height: 100vh;
  background-color: #f5f7fa;
}

.user-sidebar {
  background-color: #fff;
  border-right: 1px solid #e8ecf0;
  display: flex;
  flex-direction: column;
  box-shadow: 2px 0 12px rgba(0, 0, 0, 0.06);
}

.user-logo {
  padding: 30px 20px;
  text-align: center;
  border-bottom: 1px solid #f0f0f0;
  background: linear-gradient(135deg, #4facfe 0%, #00f2fe 100%);
}

.user-logo .logo-icon {
  width: 64px;
  height: 64px;
  margin: 0 auto 15px;
  background: rgba(255, 255, 255, 0.2);
  border-radius: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
}

.user-logo h3 {
  color: #fff;
  margin: 0 0 5px;
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 0.5px;
}

.user-logo .logo-subtitle {
  color: rgba(255, 255, 255, 0.8);
  font-size: 12px;
  margin: 0;
  letter-spacing: 1px;
}

.user-side-menu {
  flex: 1;
  border-right: none;
  padding-top: 20px;
}

.user-side-menu .el-menu-item {
  margin: 0 12px;
  border-radius: 8px;
  margin-bottom: 8px;
  height: 48px;
  line-height: 48px;
}

.user-side-menu .el-menu-item.is-active {
  background-color: #e6f7ff;
  color: #1890ff;
}

.user-side-menu .el-menu-item:hover {
  background-color: #f5f7fa;
}

.sidebar-footer {
  padding: 16px;
  border-top: 1px solid #f0f0f0;
}

.user-profile {
  display: flex;
  align-items: center;
  cursor: pointer;
  padding: 8px 12px;
  border-radius: 8px;
  transition: background-color 0.2s;
}

.user-profile:hover {
  background-color: #f5f7fa;
}

.user-profile .avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  margin-right: 12px;
}

.user-profile .profile-info {
  flex: 1;
  text-align: left;
}

.user-profile .profile-info .name {
  display: block;
  font-size: 14px;
  font-weight: 500;
  color: #303133;
}

.user-profile .profile-info .role {
  display: block;
  font-size: 12px;
  color: #909399;
}

.user-profile .arrow {
  color: #c0c4cc;
  font-size: 14px;
}

.user-header {
  background-color: #fff;
  border-bottom: 1px solid #e8ecf0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 30px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}

.user-header .header-title h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: #303133;
}

.user-header .header-tools {
  display: flex;
  gap: 12px;
}

.user-main {
  background-color: #f5f7fa;
  padding: 24px;
  height: calc(100vh - 120px);
  overflow-y: auto;
}
</style>
