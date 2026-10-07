
<template>
  <div class="account-management">
    <div class="page-header">
      <h2>账号管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="handleAdd">
          <el-icon><Plus /></el-icon> 添加账号
        </el-button>
        <el-button type="danger" @click="handleLogout">
          <el-icon><SwitchButton /></el-icon> 退出登录
        </el-button>
      </div>
    </div>

    <div class="table-container">
      <el-table :data="accounts" style="width: 100%">
        <el-table-column prop="username" label="用户名" width="150" />
        <el-table-column prop="name" label="姓名" width="150" />
        <el-table-column prop="role" label="角色" width="120">
          <template #default="{ row }">
            <el-tag :type="row.role === 'admin' ? 'danger' : 'success'">
              {{ row.role === 'admin' ? '管理员' : '使用者' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" fixed="right" width="200">
          <template #default="{ row }">
            <el-button type="primary" size="small" @click="handleEdit(row)">
              <el-icon><Edit /></el-icon> 编辑
            </el-button>
            <el-button type="danger" size="small" @click="handleDelete(row)">
              <el-icon><Delete /></el-icon> 删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="500px">
      <el-alert v-if="formError" :title="formError" type="error" :closable="false" show-icon style="margin-bottom: 16px" />
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="isEdit" maxlength="20" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item label="姓名" prop="name">
          <el-input v-model="form.name" maxlength="100" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-select v-model="form.role" placeholder="请选择角色" style="width: 100%">
            <el-option label="管理员" value="admin" />
            <el-option label="使用者" value="user" />
          </el-select>
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" maxlength="128" :placeholder="isEdit ? '留空表示不修改密码' : '请输入密码'" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" :disabled="submitting" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Edit, Delete, SwitchButton } from '@element-plus/icons-vue'
import { accountsApi, authApi } from '@/features/accounts/api'
import { clearSession, currentUser, setCurrentUser } from '@/features/accounts/session'
import { useRouter } from 'vue-router'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'

const accounts = ref([])
const dialogVisible = ref(false)
const formRef = ref(null)
const isEdit = ref(false)
const submitting = ref(false)
const formError = ref('')
const router = useRouter()

const defaultForm = {
  id: null,
  username: '',
  name: '',
  role: 'user',
  password: ''
}

const form = reactive({ ...defaultForm })

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { validator: (rule, value, callback) => value.trim().length >= 3 && value.trim().length <= 20 ? callback() : callback(new Error('用户名长度应为 3 至 20 位')), trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
  password: [{ validator: (rule, value, callback) => (isEdit.value && !value) || (value && value.length >= 6 && value.length <= 128) ? callback() : callback(new Error('密码长度应为 6 至 128 位')), trigger: 'blur' }]
}

const dialogTitle = computed(() => isEdit.value ? '编辑账号' : '添加账号')

const loadAccounts = async () => {
  try {
    const response = await accountsApi.getAll()
    accounts.value = response.data || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '账号加载失败'))
  }
}

const handleAdd = () => {
  isEdit.value = false
  formError.value = ''
  resetForm(form, defaultForm)
  dialogVisible.value = true
}

const handleEdit = (row) => {
  isEdit.value = true
  formError.value = ''
  resetForm(form, defaultForm, {
    id: row.id,
    username: row.username,
    name: row.name,
    role: row.role,
    password: ''
  })
  dialogVisible.value = true
}

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm(
      `确定要删除账号 "${row.name}" 吗？`,
      '删除确认',
      {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await accountsApi.delete(row.id)
    ElMessage.success('删除成功')
    if (String(currentUser.value?.id) === String(row.id)) {
      clearSession()
      await router.push('/login')
      return
    }
    await loadAccounts()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(getErrorMessage(error, '删除失败'))
  }
}

const handleSubmit = async () => {
  if (!formRef.value || submitting.value) return

  submitting.value = true
  formError.value = ''
  try {
    await formRef.value.validate()
    submitting.value = true
    const payload = { name: form.name.trim(), role: form.role }
    if (!payload.name) throw new Error('请输入姓名')
    if (form.password) payload.password = form.password
    const response = isEdit.value
      ? await accountsApi.update(form.id, payload)
      : await accountsApi.create({ ...payload, username: form.username.trim(), password: form.password })
    const editingCurrentAccount = isEdit.value && String(currentUser.value?.id) === String(form.id)
    if (editingCurrentAccount) setCurrentUser(response.data)
    ElMessage.success(isEdit.value ? '修改成功' : '添加成功')
    dialogVisible.value = false
    if (editingCurrentAccount && form.password) {
      clearSession()
      ElMessage.success('密码已更新，请重新登录')
      await router.push('/login')
      return
    }
    if (editingCurrentAccount && response.data.role === 'user') {
      await router.push('/user-dashboard')
      return
    }
    await loadAccounts()
  } catch (error) {
    if (error !== false) {
      formError.value = getErrorMessage(error, '保存失败')
      ElMessage.error(formError.value)
    }
  } finally {
    submitting.value = false
  }
}

const handleLogout = async () => {
  try {
    await authApi.logout()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '退出失败'))
  } finally {
    clearSession()
    await router.push('/login')
  }
}

onMounted(loadAccounts)
</script>

<style scoped>
.account-management {
  padding: 20px;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.page-header h2 {
  margin: 0;
  color: #333;
}

.table-container {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.1);
}
</style>
