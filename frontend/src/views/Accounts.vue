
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
        <el-table-column prop="password" label="密码" width="150">
          <template #default="{ row }">
            ********
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" fixed="right" width="200">
          <template #default="{ row }">
            <el-button type="primary" size="small" @click="handleEdit(row)">
              <el-icon><Edit /></el-icon> 编辑
            </el-button>
            <el-button type="danger" size="small" @click="handleDelete(row)" :disabled="row.username === 'admin'">
              <el-icon><Delete /></el-icon> 删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="500px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="isEdit" placeholder="请输入用户名" />
        </el-form-item>
        <el-form-item label="姓名" prop="name">
          <el-input v-model="form.name" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-select v-model="form.role" placeholder="请选择角色" style="width: 100%">
            <el-option label="管理员" value="admin" />
            <el-option label="使用者" value="user" />
          </el-select>
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Edit, Delete, SwitchButton } from '@element-plus/icons-vue'

const accounts = ref([])
const dialogVisible = ref(false)
const formRef = ref(null)
const isEdit = ref(false)

const defaultForm = {
  username: '',
  name: '',
  role: 'user',
  password: ''
}

const form = reactive({ ...defaultForm })

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const dialogTitle = computed(() => isEdit.value ? '编辑账号' : '添加账号')

const loadAccounts = () => {
  const usersStr = localStorage.getItem('users')
  if (usersStr) {
    accounts.value = JSON.parse(usersStr)
  } else {
    accounts.value = [
      { username: 'admin', name: '管理员', role: 'admin', password: '123456', createTime: '2024-01-01 10:00:00' },
      { username: 'user1', name: '使用者', role: 'user', password: '123456', createTime: '2024-01-01 10:00:00' }
    ]
    saveAccounts()
  }
}

const saveAccounts = () => {
  localStorage.setItem('users', JSON.stringify(accounts.value))
}

const handleAdd = () => {
  isEdit.value = false
  Object.assign(form, defaultForm)
  dialogVisible.value = true
}

const handleEdit = (row) => {
  isEdit.value = true
  Object.assign(form, {
    username: row.username,
    name: row.name,
    role: row.role,
    password: row.password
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
    const index = accounts.value.findIndex(acc => acc.username === row.username)
    if (index !== -1) {
      accounts.value.splice(index, 1)
      saveAccounts()
      ElMessage.success('删除成功')
    }
  } catch {
    // 用户取消
  }
}

const handleSubmit = async () => {
  if (!formRef.value) return

  await formRef.value.validate((valid) => {
    if (valid) {
      if (isEdit.value) {
        const index = accounts.value.findIndex(acc => acc.username === form.username)
        if (index !== -1) {
          accounts.value[index] = {
            ...accounts.value[index],
            name: form.name,
            role: form.role,
            password: form.password
          }
          ElMessage.success('修改成功')

          const currentUserStr = localStorage.getItem('user')
          if (currentUserStr) {
            const currentUser = JSON.parse(currentUserStr)
            if (currentUser.username === form.username) {
              localStorage.setItem('user', JSON.stringify({
                username: form.username,
                role: form.role,
                name: form.name
              }))
            }
          }
        }
      } else {
        const exists = accounts.value.some(acc => acc.username === form.username)
        if (exists) {
          ElMessage.error('用户名已存在')
          return
        }
        accounts.value.push({
          ...form,
          createTime: new Date().toLocaleString('zh-CN')
        })
        ElMessage.success('添加成功')
      }

      saveAccounts()
      dialogVisible.value = false
    }
  })
}

const handleLogout = () => {
  localStorage.removeItem('token')
  localStorage.removeItem('user')
  window.location.href = '/login'
}

loadAccounts()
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
