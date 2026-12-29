<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { getErrorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const mode = ref<'login' | 'register'>('login')
const form = reactive({ username: '', displayName: '', password: '', confirmPassword: '' })
const loading = ref(false)

async function submit() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    if (mode.value === 'register') {
      if (form.password !== form.confirmPassword) {
        ElMessage.warning('两次输入的密码不一致')
        return
      }
      await auth.register({
        username: form.username.trim(),
        displayName: form.displayName.trim() || undefined,
        password: form.password,
        confirmPassword: form.confirmPassword,
      })
      ElMessage.success('注册成功，请登录')
      mode.value = 'login'
      form.password = ''
      form.confirmPassword = ''
      return
    }
    await auth.login({ username: form.username.trim(), password: form.password })
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.replace(redirect)
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <el-card class="login-card" shadow="always">
      <template #header>
        <div class="login-card__header">
          <h1>校园共享电动车运维调度管理系统</h1>
          <p>四川大学锦江学院 · 运维调度与管理平台</p>
        </div>
      </template>
      <el-form label-position="top" @submit.prevent="submit">
        <el-form-item v-if="mode === 'register'" label="姓名">
          <el-input v-model="form.displayName" placeholder="请输入姓名（可选）" />
        </el-form-item>
        <el-form-item label="用户名">
          <el-input
            v-model="form.username"
            autocomplete="username"
            placeholder="请输入学号/工号或用户名"
          />
        </el-form-item>
        <el-form-item label="密码">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :autocomplete="mode === 'register' ? 'new-password' : 'current-password'"
            placeholder="请输入密码"
            @keyup.enter="submit"
          />
        </el-form-item>
        <el-form-item v-if="mode === 'register'" label="确认密码">
          <el-input
            v-model="form.confirmPassword"
            type="password"
            show-password
            autocomplete="new-password"
            placeholder="请再次输入密码"
            @keyup.enter="submit"
          />
        </el-form-item>
        <el-button type="primary" :loading="loading" class="login-card__submit" @click="submit">
          {{ mode === 'register' ? '注册师生账号' : '登录' }}
        </el-button>
        <el-button
          link
          type="primary"
          class="login-card__switch"
          @click="mode = mode === 'login' ? 'register' : 'login'"
        >
          {{ mode === 'login' ? '没有账号？师生自行注册' : '已有账号？返回登录' }}
        </el-button>
      </el-form>
      <p class="login-card__hint">
        师生可自行注册（默认师生用户角色）；运维、运营、管理员账号由管理员在用户管理中创建。
      </p>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: linear-gradient(135deg, #eef4ff 0%, #f5f7fa 55%, #e8f5f1 100%);
}

.login-card {
  width: min(440px, 100%);
  border-radius: 12px;
}

.login-card__header h1 {
  margin: 0;
  font-size: 20px;
  color: #303133;
}

.login-card__header p {
  margin: 8px 0 0;
  color: #909399;
}

.login-card__submit {
  width: 100%;
  margin-top: 8px;
}

.login-card__switch {
  width: 100%;
  margin: 8px 0 0;
}

.login-card__hint {
  margin: 16px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
}
</style>
