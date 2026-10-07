<template>
  <div class="login-container">
    <div class="login-box">
      <div class="login-header">
        <h2>学校共享电动车管理系统</h2>
      </div>
      
      <el-tabs v-model="activeTab" class="login-tabs">
        <!-- 登录表单 -->
        <el-tab-pane label="登录" name="login">
          <el-form ref="loginFormRef" :model="loginForm" :rules="loginRules" class="login-form">
            <el-form-item prop="username">
              <el-input
                v-model="loginForm.username"
                maxlength="20"
                placeholder="请输入用户名"
                :prefix-icon="User"
                size="large" />
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="loginForm.password"
                maxlength="128"
                type="password"
                placeholder="请输入密码"
                :prefix-icon="Lock"
                size="large"
                @keyup.enter="handleLogin" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" size="large" style="width: 100%;" :loading="loading" @click="handleLogin">
                登 录
              </el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>
        
        <!-- 注册表单 -->
        <el-tab-pane label="注册" name="register">
          <el-form ref="registerFormRef" :model="registerForm" :rules="registerRules" class="login-form">
            <el-form-item prop="username">
              <el-input
                v-model="registerForm.username"
                maxlength="20"
                placeholder="请输入用户名"
                :prefix-icon="User"
                size="large" />
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="registerForm.password"
                maxlength="128"
                type="password"
                placeholder="请输入密码"
                :prefix-icon="Lock"
                size="large" />
            </el-form-item>
            <el-form-item prop="confirmPassword">
              <el-input
                v-model="registerForm.confirmPassword"
                maxlength="128"
                type="password"
                placeholder="请确认密码"
                :prefix-icon="Lock"
                size="large"
                @keyup.enter="handleRegister" />
            </el-form-item>
            <el-form-item>
              <el-button type="success" size="large" style="width: 100%;" :loading="registerLoading" @click="handleRegister">
                注 册
              </el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>
      </el-tabs>
      
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import { authApi } from '@/features/accounts/api'
import { saveSession } from '@/features/accounts/session'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'

const router = useRouter()
const loginFormRef = ref(null)
const registerFormRef = ref(null)
const loading = ref(false)
const registerLoading = ref(false)
const activeTab = ref('login')

const loginForm = reactive({
  username: '',
  password: ''
})

const registerForm = reactive({
  username: '',
  password: '',
  confirmPassword: ''
})

const validateConfirmPassword = (rule, value, callback) => {
  if (value !== registerForm.password) {
    callback(new Error('两次输入的密码不一致'))
  } else {
    callback()
  }
}

const loginRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { validator: (rule, value, callback) => value.trim().length >= 3 && value.trim().length <= 20 ? callback() : callback(new Error('用户名长度应为 3 至 20 位')), trigger: 'blur' }
  ],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const registerRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { validator: (rule, value, callback) => value.trim().length >= 3 && value.trim().length <= 20 ? callback() : callback(new Error('用户名长度应为 3 至 20 位')), trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 128, message: '密码长度应为 6 至 128 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请确认密码', trigger: 'blur' },
    { validator: validateConfirmPassword, trigger: 'blur' }
  ]
}

const handleLogin = async () => {
  if (!loginFormRef.value || loading.value) return
  loading.value = true
  try {
    await loginFormRef.value.validate()
    loading.value = true
    const response = await authApi.login({ username: loginForm.username.trim(), password: loginForm.password })
    saveSession(response.data.token, response.data.user)
    ElMessage.success(`欢迎, ${response.data.user.name || response.data.user.username}`)
    await router.push(response.data.user.role === 'admin' ? '/' : '/user-dashboard')
  } catch (error) {
    if (error !== false) ElMessage.error(getErrorMessage(error, '登录失败'))
  } finally {
    loading.value = false
  }
}

const handleRegister = async () => {
  if (!registerFormRef.value || registerLoading.value) return

  registerLoading.value = true
  try {
    await registerFormRef.value.validate()
    registerLoading.value = true
    await authApi.register({ username: registerForm.username.trim(), password: registerForm.password })
    ElMessage.success('注册成功，请登录')
    activeTab.value = 'login'
    loginForm.username = registerForm.username
    resetForm(registerForm, { username: '', password: '', confirmPassword: '' })
  } catch (error) {
    if (error !== false) ElMessage.error(getErrorMessage(error, '注册失败'))
  } finally {
    registerLoading.value = false
  }
}
</script>

<style scoped>
.login-container {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
}

.login-box {
  width: 400px;
  padding: 40px;
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.2);
}

.login-header {
  text-align: center;
  margin-bottom: 20px;
}

.login-header h2 {
  margin: 0;
  color: #333;
  font-size: 24px;
}

.login-tabs {
  margin-bottom: 10px;
}

.login-tabs :deep(.el-tabs__header) {
  margin-bottom: 20px;
}

.login-tabs :deep(.el-tabs__nav-wrap::after) {
  display: none;
}

.login-tabs :deep(.el-tabs__item) {
  font-size: 16px;
  font-weight: 500;
  padding: 0 20px;
}

.login-form {
  margin-top: 10px;
}

.login-tip {
  text-align: center;
  margin-top: 20px;
  color: #999;
  font-size: 12px;
}

.tip-title {
  display: block;
  color: #666;
  font-weight: bold;
  margin-bottom: 5px;
}
</style>
