<template>
  <div class="violations">
    <div class="page-header">
      <h2>违规管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="showAddDialog">
          <el-icon><Plus /></el-icon> 添加违规
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <div class="grid-container" style="margin-bottom: 20px;">
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('DETECTED') }}</div>
        <div class="stat-label">已检测</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('PENDING') }}</div>
        <div class="stat-label">待处理</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('PROCESSING') }}</div>
        <div class="stat-label">处理中</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('RESOLVED') }}</div>
        <div class="stat-label">已处理</div>
      </div>
    </div>

    <div class="filter-bar">
      <el-input v-model="searchText" placeholder="搜索违规编号/车辆" class="search-input" clearable />
      <el-select v-model="filterStatus" placeholder="状态筛选" clearable>
        <el-option label="全部" value="" />
        <el-option label="已检测" value="DETECTED" />
        <el-option label="待处理" value="PENDING" />
        <el-option label="处理中" value="PROCESSING" />
        <el-option label="已处理" value="RESOLVED" />
        <el-option label="已过期" value="EXPIRED" />
      </el-select>
      <el-select v-model="filterType" placeholder="类型筛选" clearable>
        <el-option label="全部" value="" />
        <el-option label="违规停车" value="ILLEGAL_PARKING" />
        <el-option label="超速行驶" value="SPEEDING" />
        <el-option label="区域外行驶" value="WRONG_AREA" />
        <el-option label="闯红灯" value="RUSHING_RED_LIGHT" />
        <el-option label="闯入禁区" value="TRESPASSING" />
      </el-select>
    </div>

    <div class="table-container">
      <el-table :data="filteredViolations" stripe style="width: 100%">
        <el-table-column prop="violationNumber" label="违规编号" width="150" />
        <el-table-column prop="type" label="类型" width="120">
          <template #default="{ row }">
            <el-tag :type="getTypeTagType(row.type)">{{ getTypeText(row.type) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusTagType(row.status)">{{ getStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="vehicleNumber" label="车辆" width="100" />
        <el-table-column prop="location" label="位置" />
        <el-table-column prop="violationTime" label="违规时间" width="160">
          <template #default="{ row }">
            {{ formatDateTime(row.violationTime) }}
          </template>
        </el-table-column>
        <el-table-column prop="workOrderNumber" label="工单号" width="150" />
        <el-table-column label="操作" fixed="right" width="300">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="showHandleDialog(row)">处理</el-button>
            <el-button size="small" type="info" @click="showDetailDialog(row)">详情</el-button>
            <el-button size="small" type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="addDialogVisible" title="添加违规" width="600px" class="form-dialog">
      <el-form :model="violationForm" label-width="100px">
        <el-form-item label="违规类型">
          <el-select v-model="violationForm.type" placeholder="请选择违规类型" style="width: 100%">
            <el-option label="违规停车" value="ILLEGAL_PARKING" />
            <el-option label="超速行驶" value="SPEEDING" />
            <el-option label="区域外行驶" value="WRONG_AREA" />
            <el-option label="闯红灯" value="RUSHING_RED_LIGHT" />
            <el-option label="闯入禁区" value="TRESPASSING" />
          </el-select>
        </el-form-item>
        <el-form-item label="车辆">
          <el-select v-model="violationForm.vehicleId" placeholder="请选择车辆" filterable style="width: 100%">
            <el-option v-for="vehicle in vehicles" :key="vehicle.id" :label="vehicle.vehicleNumber" :value="vehicle.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="位置">
          <el-input v-model="violationForm.location" placeholder="请输入违规位置" />
        </el-form-item>
        <el-form-item label="违规时间">
          <el-date-picker v-model="violationForm.violationTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ssZ" placeholder="请选择违规时间" style="width: 100%" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="violationForm.description" type="textarea" placeholder="请输入违规描述" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="handleDialogVisible" title="处理违规" width="500px">
      <el-form :model="handleForm" label-width="100px">
        <el-form-item label="违规编号">
          <span>{{ handleForm.violationNumber }}</span>
        </el-form-item>
        <el-form-item label="处理结果">
          <el-input v-model="handleForm.handlingResult" type="textarea" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleViolation">确认处理</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailDialogVisible" title="违规详情" width="600px">
      <div class="detail-section" v-if="selectedViolation">
        <h4>基本信息</h4>
        <div class="detail-row">
          <span class="detail-label">违规编号:</span>
          <span class="detail-value">{{ selectedViolation.violationNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">类型:</span>
          <span class="detail-value"><el-tag>{{ getTypeText(selectedViolation.type) }}</el-tag></span>
        </div>
        <div class="detail-row">
          <span class="detail-label">状态:</span>
          <span class="detail-value"><el-tag :type="getStatusTagType(selectedViolation.status)">{{ getStatusText(selectedViolation.status) }}</el-tag></span>
        </div>
        <div class="detail-row">
          <span class="detail-label">车辆:</span>
          <span class="detail-value">{{ selectedViolation.vehicleNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">位置:</span>
          <span class="detail-value">{{ selectedViolation.location }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">时间:</span>
          <span class="detail-value">{{ formatDateTime(selectedViolation.violationTime) }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">描述:</span>
          <span class="detail-value">{{ selectedViolation.description }}</span>
        </div>
        <div class="detail-row" v-if="selectedViolation.handlingResult">
          <span class="detail-label">处理结果:</span>
          <span class="detail-value">{{ selectedViolation.handlingResult }}</span>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { violationsApi } from '@/features/incidents/api'
import { vehiclesApi } from '@/features/fleet/api'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'
import { toShanghaiDateTime } from '@/shared/forms/datetime'
import { violationPayload } from '@/features/incidents/forms'

const violations = ref([])
const vehicles = ref([])
const searchText = ref('')
const filterStatus = ref('')
const filterType = ref('')
const addDialogVisible = ref(false)
const handleDialogVisible = ref(false)
const detailDialogVisible = ref(false)
const saving = ref(false)
const selectedViolation = ref(null)

const newViolationForm = () => ({
  type: '',
  vehicleId: null,
  location: '',
  violationTime: toShanghaiDateTime(new Date()),
  description: ''
})
const violationForm = reactive(newViolationForm())

const handleForm = reactive({
  id: null,
  violationNumber: '',
  handlingResult: ''
})

const filteredViolations = computed(() => {
  return violations.value.filter(v => {
    const matchSearch = !searchText.value ||
      v.violationNumber.includes(searchText.value) ||
      (v.vehicleNumber && v.vehicleNumber.includes(searchText.value))
    const matchStatus = !filterStatus.value || v.status === filterStatus.value
    const matchType = !filterType.value || v.type === filterType.value
    return matchSearch && matchStatus && matchType
  })
})

const countByStatus = (status) => violations.value.filter(v => v.status === status).length

const getTypeTagType = (type) => {
  const types = {
    ILLEGAL_PARKING: 'danger',
    SPEEDING: 'warning',
    WRONG_AREA: 'warning',
    RUSHING_RED_LIGHT: 'danger',
    TRESPASSING: 'danger'
  }
  return types[type] || 'info'
}

const getTypeText = (type) => {
  const texts = {
    ILLEGAL_PARKING: '违规停车',
    SPEEDING: '超速行驶',
    WRONG_AREA: '区域外行驶',
    RUSHING_RED_LIGHT: '闯红灯',
    TRESPASSING: '闯入禁区'
  }
  return texts[type] || type
}

const getStatusTagType = (status) => {
  const types = {
    DETECTED: 'info',
    PENDING: 'warning',
    PROCESSING: 'primary',
    RESOLVED: 'success',
    EXPIRED: 'info'
  }
  return types[status] || 'info'
}

const getStatusText = (status) => {
  const texts = {
    DETECTED: '已检测',
    PENDING: '待处理',
    PROCESSING: '处理中',
    RESOLVED: '已处理',
    EXPIRED: '已过期'
  }
  return texts[status] || status
}

const formatDateTime = (date) => {
  if (!date) return '-'
  return new Date(date).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai' })
}

const showAddDialog = () => {
  resetForm(violationForm, newViolationForm())
  addDialogVisible.value = true
}

const handleSave = async () => {
  if (saving.value) return
  saving.value = true
  try {
    await violationsApi.create(violationPayload(violationForm, vehicles.value))
    ElMessage.success('添加成功')
    addDialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '添加失败'))
  } finally {
    saving.value = false
  }
}

const showHandleDialog = (row) => {
  Object.assign(handleForm, {
    id: row.id,
    violationNumber: row.violationNumber,
    handlingResult: ''
  })
  handleDialogVisible.value = true
}

const handleViolation = async () => {
  if (saving.value) return
  saving.value = true
  try {
    const result = handleForm.handlingResult.trim()
    if (!result) throw new Error('请填写处理结果')
    await violationsApi.handle(handleForm.id, result, null)
    ElMessage.success('处理成功')
    handleDialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '处理失败'))
  } finally {
    saving.value = false
  }
}

const showDetailDialog = (row) => {
  selectedViolation.value = row
  detailDialogVisible.value = true
}

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm('确定要删除该违规记录吗？', '删除确认', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await violationsApi.delete(row.id)
    ElMessage.success('删除成功')
    refreshData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error, '删除失败'))
    }
  }
}

const refreshData = async () => {
  try {
    const res = await violationsApi.getAll()
    if (res.success) {
      violations.value = res.data || []
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '违规记录加载失败'))
  }
}

const loadVehicles = async () => {
  try {
    const res = await vehiclesApi.getAll()
    if (res.success) {
      vehicles.value = res.data || []
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '车辆选项加载失败'))
  }
}

onMounted(() => {
  loadVehicles()
  refreshData()
})
</script>
