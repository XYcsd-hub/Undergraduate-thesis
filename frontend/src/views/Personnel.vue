<template>
  <div class="personnel">
    <div class="page-header">
      <h2>运维人员管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="showAddDialog">
          <el-icon><Plus /></el-icon> 添加人员
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <div class="grid-container" style="margin-bottom: 20px;">
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('AVAILABLE') }}</div>
        <div class="stat-label">空闲</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('BUSY') }}</div>
        <div class="stat-label">忙碌</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('OFF_DUTY') }}</div>
        <div class="stat-label">下班</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('ON_LEAVE') }}</div>
        <div class="stat-label">请假</div>
      </div>
    </div>

    <div class="filter-bar">
      <el-input v-model="searchText" placeholder="搜索姓名/工号" class="search-input" clearable />
      <el-select v-model="filterStatus" placeholder="状态筛选" clearable>
        <el-option label="全部" value="" />
        <el-option label="空闲" value="AVAILABLE" />
        <el-option label="忙碌" value="BUSY" />
        <el-option label="下班" value="OFF_DUTY" />
        <el-option label="请假" value="ON_LEAVE" />
      </el-select>
    </div>

    <div class="table-container">
      <el-table :data="filteredPersonnel" stripe style="width: 100%">
        <el-table-column prop="name" label="姓名" width="100" />
        <el-table-column prop="employeeNumber" label="工号" width="120" />
        <el-table-column prop="phone" label="电话" width="120" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusTagType(row.status)">{{ getStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="shiftSchedule" label="排班" />
        <el-table-column prop="joinDate" label="入职日期" width="120">
          <template #default="{ row }">
            {{ formatDate(row.joinDate) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="200">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="showEditDialog(row)">编辑</el-button>
            <el-button size="small" type="warning" @click="showStatusDialog(row)">状态</el-button>
            <el-button size="small" type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" class="form-dialog">
      <el-form :model="personnelForm" label-width="100px">
        <el-form-item label="姓名">
          <el-select v-model="personnelForm.name" placeholder="请选择使用者姓名" style="width: 100%" :disabled="isEdit">
            <el-option v-for="account in availableAccounts" :key="account.username" :label="account.name" :value="account.name" />
          </el-select>
        </el-form-item>
        <el-form-item label="工号">
          <el-input v-model="personnelForm.employeeNumber" :disabled="isEdit" />
        </el-form-item>
        <el-form-item label="电话">
          <el-input v-model="personnelForm.phone" />
        </el-form-item>
        <el-form-item label="排班">
          <el-input v-model="personnelForm.shiftSchedule" placeholder="如: 周一至周五 9:00-18:00" />
        </el-form-item>
        <el-form-item label="入职日期">
          <el-date-picker v-model="personnelForm.joinDate" type="date" value-format="YYYY-MM-DD" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="statusDialogVisible" title="修改状态" width="400px">
      <el-form :model="statusForm" label-width="100px">
        <el-form-item label="姓名">
          <span>{{ statusForm.name }}</span>
        </el-form-item>
        <el-form-item label="当前状态">
          <el-tag :type="getStatusTagType(statusForm.oldStatus)">{{ getStatusText(statusForm.oldStatus) }}</el-tag>
        </el-form-item>
        <el-form-item label="新状态">
          <el-select v-model="statusForm.newStatus">
            <el-option label="空闲" value="AVAILABLE" />
            <el-option label="忙碌" value="BUSY" />
            <el-option label="下班" value="OFF_DUTY" />
            <el-option label="请假" value="ON_LEAVE" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="statusDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleStatusChange">确认</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { accountsApi } from '@/features/accounts/api'
import { personnelApi } from '@/features/operations/api'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'
import { personnelPayload } from '@/features/operations/forms'
import { toDateOnly } from '@/shared/forms/datetime'

const personnel = ref([])
const accounts = ref([])
const searchText = ref('')
const filterStatus = ref('')
const dialogVisible = ref(false)
const statusDialogVisible = ref(false)
const dialogTitle = ref('添加人员')
const isEdit = ref(false)
const saving = ref(false)

const newPersonnelForm = () => ({
  id: null,
  name: '',
  employeeNumber: '',
  phone: '',
  shiftSchedule: '',
  joinDate: null
})
const personnelForm = reactive(newPersonnelForm())

const statusForm = reactive({
  id: null,
  name: '',
  oldStatus: '',
  newStatus: ''
})

const availableAccounts = computed(() => {
  return accounts.value.filter(acc => acc.role === 'user')
})

const filteredPersonnel = computed(() => {
  return personnel.value.filter(p => {
    const matchSearch = !searchText.value ||
      p.name.includes(searchText.value) ||
      (p.employeeNumber && p.employeeNumber.includes(searchText.value))
    const matchStatus = !filterStatus.value || p.status === filterStatus.value
    return matchSearch && matchStatus
  })
})

const countByStatus = (status) => {
  return personnel.value.filter(p => p.status === status).length
}

const getStatusTagType = (status) => {
  const types = {
    AVAILABLE: 'success',
    BUSY: 'warning',
    OFF_DUTY: 'info',
    ON_LEAVE: 'danger'
  }
  return types[status] || 'info'
}

const getStatusText = (status) => {
  const texts = {
    AVAILABLE: '空闲',
    BUSY: '忙碌',
    OFF_DUTY: '下班',
    ON_LEAVE: '请假'
  }
  return texts[status] || status
}

const formatDate = (date) => {
  if (!date) return '-'
  return new Date(date).toLocaleDateString('zh-CN', { timeZone: 'Asia/Shanghai' })
}

const loadAccounts = async () => {
  const response = await accountsApi.getAll()
  accounts.value = response.data || []
}

const showAddDialog = () => {
  isEdit.value = false
  dialogTitle.value = '添加人员'
  loadAccounts().catch(error => ElMessage.error(getErrorMessage(error, '账号加载失败')))
  resetForm(personnelForm, newPersonnelForm())
  dialogVisible.value = true
}

const showEditDialog = (row) => {
  isEdit.value = true
  dialogTitle.value = '编辑人员'
  resetForm(personnelForm, newPersonnelForm(), { ...row, joinDate: toDateOnly(row.joinDate) })
  dialogVisible.value = true
}

const handleSave = async () => {
  if (saving.value) return
  saving.value = true
  try {
    const payload = personnelPayload(personnelForm, !isEdit.value)
    if (isEdit.value) {
      await personnelApi.update(personnelForm.id, payload)
      ElMessage.success('更新成功')
    } else {
      await personnelApi.create(payload)
      ElMessage.success('添加成功')
    }
    dialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '操作失败'))
  } finally {
    saving.value = false
  }
}

const showStatusDialog = (row) => {
  Object.assign(statusForm, {
    id: row.id,
    name: row.name,
    oldStatus: row.status,
    newStatus: ''
  })
  statusDialogVisible.value = true
}

const handleStatusChange = async () => {
  if (saving.value) return
  saving.value = true
  try {
    if (!statusForm.newStatus) throw new Error('请选择新状态')
    await personnelApi.updateStatus(statusForm.id, statusForm.newStatus)
    ElMessage.success('状态更新成功')
    statusDialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '状态更新失败'))
  } finally {
    saving.value = false
  }
}

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm(`确定删除 ${row.name}?`, '提示', { type: 'warning' })
    await personnelApi.delete(row.id)
    ElMessage.success('删除成功')
    refreshData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(getErrorMessage(error, '删除失败'))
  }
}

const refreshData = async () => {
  try {
    const res = await personnelApi.getAll()
    if (res.success) {
      personnel.value = res.data || []
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '人员数据加载失败'))
  }
}

onMounted(() => {
  loadAccounts().catch(error => ElMessage.error(getErrorMessage(error, '账号加载失败')))
  refreshData()
})
</script>
