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
                placeholder="请输入用户名"
                :prefix-icon="User"
                size="large" />
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="loginForm.password"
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
                placeholder="请输入用户名"
                :prefix-icon="User"
                size="large" />
            </el-form-item>
            <el-form-item prop="password">
              <el-input
                v-model="registerForm.password"
                type="password"
                placeholder="请输入密码"
                :prefix-icon="Lock"
                size="large" />
            </el-form-item>
            <el-form-item prop="confirmPassword">
              <el-input
                v-model="registerForm.confirmPassword"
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
      
      <div class="login-tip">
        <el-row :gutter="20">
          <el-col :span="12">
            <span class="tip-title">管理员</span>
            <span>admin / 123456</span>
          </el-col>
          <el-col :span="12">
            <span class="tip-title">使用者</span>
            <span>user1 / 123456</span>
          </el-col>
        </el-row>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'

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
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const registerRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, message: '用户名长度不能少于3位', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码长度不能少于6位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请确认密码', trigger: 'blur' },
    { validator: validateConfirmPassword, trigger: 'blur' }
  ]
}

// 初始化默认用户列表
const initDefaultUsers = () => {
  const existingUsers = localStorage.getItem('users')
  if (!existingUsers) {
    const defaultUsers = [
      { username: 'admin', password: '123456', role: 'admin', name: '管理员' },
      { username: 'user1', password: '123456', role: 'user', name: '使用者' }
    ]
    localStorage.setItem('users', JSON.stringify(defaultUsers))
  }
}

const handleLogin = async () => {
  if (!loginFormRef.value) return

  await loginFormRef.value.validate((valid) => {
    if (valid) {
      loading.value = true

      setTimeout(() => {
        // 初始化默认用户
        initDefaultUsers()
        
        // 从 localStorage 获取用户列表
        const usersStr = localStorage.getItem('users')
        const users = usersStr ? JSON.parse(usersStr) : []
        
        // 查找用户
        const user = users.find(u => u.username === loginForm.username)
        
        if (user && user.password === loginForm.password) {
          localStorage.setItem('token', 'mock-token-' + Date.now())
          localStorage.setItem('user', JSON.stringify({
            username: user.username,
            role: user.role,
            name: user.name,
            password: user.password
          }))
          ElMessage.success(`欢迎, ${user.name}`)

          router.push('/')
        } else {
          ElMessage.error('用户名或密码错误')
        }
        loading.value = false
      }, 500)
    }
  })
}

const handleRegister = async () => {
  if (!registerFormRef.value) return

  await registerFormRef.value.validate((valid) => {
    if (valid) {
      registerLoading.value = true

      setTimeout(() => {
        // 初始化默认用户
        initDefaultUsers()
        
        // 从 localStorage 获取用户列表
        const usersStr = localStorage.getItem('users')
        let users = usersStr ? JSON.parse(usersStr) : []
        
        // 检查用户名是否已存在
        const existingUser = users.find(u => u.username === registerForm.username)
        
        if (existingUser) {
          ElMessage.error('用户名已存在')
          registerLoading.value = false
          return
        }
        
        // 创建新用户
        const newUser = {
          username: registerForm.username,
          name: registerForm.username, // 用用户名作为姓名
          password: registerForm.password,
          role: 'user' // 注册的用户默认是使用者角色
        }
        
        users.push(newUser)
        localStorage.setItem('users', JSON.stringify(users))
        
        ElMessage.success('注册成功，请登录')
        activeTab.value = 'login'
        
        // 清空注册表单
        registerForm.username = ''
        registerForm.password = ''
        registerForm.confirmPassword = ''
        
        registerLoading.value = false
      }, 500)
    }
  })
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
