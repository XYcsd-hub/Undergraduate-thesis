<template>
  <div class="accidents">
    <div class="page-header">
      <h2>事故管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="showAddDialog">
          <el-icon><Plus /></el-icon> 记录事故
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <div class="grid-container" style="margin-bottom: 20px;">
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('REPORTED') }}</div>
        <div class="stat-label">已上报</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('INVESTIGATING') }}</div>
        <div class="stat-label">调查中</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('RESPONSIBILITY_DETERMINED') }}</div>
        <div class="stat-label">已认定</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('RESOLVED') }}</div>
        <div class="stat-label">已解决</div>
      </div>
    </div>

    <div class="filter-bar">
      <el-input v-model="searchText" placeholder="搜索事故编号/车辆" class="search-input" clearable />
      <el-select v-model="filterStatus" placeholder="状态筛选" clearable>
        <el-option label="全部" value="" />
        <el-option label="已上报" value="REPORTED" />
        <el-option label="调查中" value="INVESTIGATING" />
        <el-option label="责任已认定" value="RESPONSIBILITY_DETERMINED" />
        <el-option label="协商中" value="NEGOTIATING" />
        <el-option label="已解决" value="RESOLVED" />
        <el-option label="已结案" value="CLOSED" />
      </el-select>
      <el-select v-model="filterType" placeholder="类型筛选" clearable>
        <el-option label="全部" value="" />
        <el-option label="碰撞" value="COLLISION" />
        <el-option label="侧翻" value="TURN_OVER" />
        <el-option label="自燃" value="FIRE" />
                <el-option label="电池爆炸" value="BATTERY_EXPLOSION" />
        <el-option label="其他" value="OTHER" />
      </el-select>
    </div>

    <div class="table-container">
      <el-table :data="filteredAccidents" stripe style="width: 100%">
        <el-table-column prop="accidentNumber" label="事故编号" width="150" />
        <el-table-column prop="type" label="类型" width="100">
          <template #default="{ row }">
            <el-tag>{{ getTypeText(row.type) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="getStatusTagType(row.status)">{{ getStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="vehicleNumber" label="车辆" width="100" />
        <el-table-column prop="location" label="位置" />
        <el-table-column prop="accidentTime" label="事故时间" width="160">
          <template #default="{ row }">
            {{ formatDateTime(row.accidentTime) }}
          </template>
        </el-table-column>
        <el-table-column prop="estimatedCost" label="预估费用" width="100">
          <template #default="{ row }">
            {{ row.estimatedCost ? '¥' + row.estimatedCost : '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="350">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="showEditDialog(row)">编辑</el-button>
            <el-button size="small" type="info" @click="showDetailDialog(row)">详情</el-button>
            <el-button size="small" type="success" @click="handleInsurance(row)" v-if="!row.insuranceProcessed">保险</el-button>
            <el-button size="small" type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="700px" class="form-dialog">
      <el-form :model="accidentForm" label-width="120px">
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="事故类型">
              <el-select v-model="accidentForm.type">
                <el-option label="碰撞" value="COLLISION" />
                <el-option label="侧翻" value="TURN_OVER" />
                <el-option label="自燃" value="FIRE" />
                <el-option label="电池爆炸" value="BATTERY_EXPLOSION" />
                <el-option label="其他" value="OTHER" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item v-if="isEdit" label="状态">
              <el-select v-model="accidentForm.status">
                <el-option label="已上报" value="REPORTED" />
                <el-option label="调查中" value="INVESTIGATING" />
                <el-option label="责任已认定" value="RESPONSIBILITY_DETERMINED" />
                <el-option label="协商中" value="NEGOTIATING" />
                <el-option label="已解决" value="RESOLVED" />
                <el-option label="已结案" value="CLOSED" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="车辆编号">
          <el-select v-model="accidentForm.vehicleId" placeholder="请选择车辆" filterable style="width: 100%">
            <el-option v-for="vehicle in vehicles" :key="vehicle.id" :label="vehicle.vehicleNumber" :value="vehicle.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="事故时间">
          <el-date-picker v-model="accidentForm.accidentTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ssZ" />
        </el-form-item>
        <el-form-item label="位置">
          <el-input v-model="accidentForm.location" />
        </el-form-item>
        <el-form-item label="事故描述">
          <el-input v-model="accidentForm.description" type="textarea" />
        </el-form-item>
        <el-form-item v-if="isEdit" label="原因分析">
          <el-input v-model="accidentForm.causeAnalysis" type="textarea" />
        </el-form-item>
        <el-form-item v-if="isEdit" label="处理结果">
          <el-input v-model="accidentForm.handlingResult" type="textarea" />
        </el-form-item>
        <el-row v-if="isEdit" :gutter="20">
          <el-col :span="12">
            <el-form-item label="责任认定">
              <el-input v-model="accidentForm.responsibility" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="预估费用">
              <el-input-number v-model="accidentForm.estimatedCost" :min="0" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailDialogVisible" title="事故详情" width="700px">
      <div class="detail-section" v-if="selectedAccident">
        <h4>基本信息</h4>
        <div class="detail-row">
          <span class="detail-label">事故编号:</span>
          <span class="detail-value">{{ selectedAccident.accidentNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">类型:</span>
          <span class="detail-value"><el-tag>{{ getTypeText(selectedAccident.type) }}</el-tag></span>
        </div>
        <div class="detail-row">
          <span class="detail-label">状态:</span>
          <span class="detail-value"><el-tag :type="getStatusTagType(selectedAccident.status)">{{ getStatusText(selectedAccident.status) }}</el-tag></span>
        </div>
        <div class="detail-row">
          <span class="detail-label">车辆:</span>
          <span class="detail-value">{{ selectedAccident.vehicleNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">位置:</span>
          <span class="detail-value">{{ selectedAccident.location }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">时间:</span>
          <span class="detail-value">{{ formatDateTime(selectedAccident.accidentTime) }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">描述:</span>
          <span class="detail-value">{{ selectedAccident.description }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">原因分析:</span>
          <span class="detail-value">{{ selectedAccident.causeAnalysis || '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">责任认定:</span>
          <span class="detail-value">{{ selectedAccident.responsibility || '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">预估费用:</span>
          <span class="detail-value">{{ selectedAccident.estimatedCost ? '¥' + selectedAccident.estimatedCost : '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">实际费用:</span>
          <span class="detail-value">{{ selectedAccident.actualCost ? '¥' + selectedAccident.actualCost : '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">保险理赔:</span>
          <span class="detail-value">{{ selectedAccident.insuranceProcessed ? '已处理' : '未处理' }}</span>
        </div>
        <div class="detail-row" v-if="selectedAccident.handlingResult">
          <span class="detail-label">处理结果:</span>
          <span class="detail-value">{{ selectedAccident.handlingResult }}</span>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { accidentsApi } from '@/features/incidents/api'
import { vehiclesApi } from '@/features/fleet/api'
import { accidentPayload } from '@/features/incidents/forms'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'
import { resolveVehicleId } from '@/features/fleet/forms'
import { toShanghaiDateTime } from '@/shared/forms/datetime'

const accidents = ref([])
const vehicles = ref([])
const searchText = ref('')
const filterStatus = ref('')
const filterType = ref('')
const dialogVisible = ref(false)
const saving = ref(false)
const detailDialogVisible = ref(false)
const dialogTitle = ref('记录事故')
const isEdit = ref(false)
const selectedAccident = ref(null)

const newAccidentForm = () => ({
  id: null,
  type: 'COLLISION',
  status: 'REPORTED',
  vehicleId: null,
  accidentTime: toShanghaiDateTime(new Date()),
  location: '',
  description: '',
  causeAnalysis: '',
  responsibility: '',
  estimatedCost: 0,
  handlingResult: ''
})
const accidentForm = reactive(newAccidentForm())

const filteredAccidents = computed(() => {
  return accidents.value.filter(a => {
    const matchSearch = !searchText.value ||
      a.accidentNumber.includes(searchText.value) ||
      (a.vehicleNumber && a.vehicleNumber.includes(searchText.value))
    const matchStatus = !filterStatus.value || a.status === filterStatus.value
    const matchType = !filterType.value || a.type === filterType.value
    return matchSearch && matchStatus && matchType
  })
})

const countByStatus = (status) => accidents.value.filter(a => a.status === status).length

const getTypeText = (type) => {
  const texts = {
    COLLISION: '碰撞',
    TURN_OVER: '侧翻',
    FIRE: '自燃',
    BATTERY_EXPLOSION: '电池爆炸',
    OTHER: '其他'
  }
  return texts[type] || type
}

const getStatusTagType = (status) => {
  const types = {
    REPORTED: 'info',
    INVESTIGATING: 'warning',
    RESPONSIBILITY_DETERMINED: 'primary',
    NEGOTIATING: 'warning',
    RESOLVED: 'success',
    CLOSED: 'info'
  }
  return types[status] || 'info'
}

const getStatusText = (status) => {
  const texts = {
    REPORTED: '已上报',
    INVESTIGATING: '调查中',
    RESPONSIBILITY_DETERMINED: '责任已认定',
    NEGOTIATING: '协商中',
    RESOLVED: '已解决',
    CLOSED: '已结案'
  }
  return texts[status] || status
}

const formatDateTime = (date) => {
  if (!date) return '-'
  return new Date(date).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai' })
}

const showAddDialog = () => {
  isEdit.value = false
  dialogTitle.value = '记录事故'
  resetForm(accidentForm, newAccidentForm())
  dialogVisible.value = true
}

const showEditDialog = (row) => {
  isEdit.value = true
  dialogTitle.value = '编辑事故'
  resetForm(accidentForm, newAccidentForm(), {
    ...row, vehicleId: resolveVehicleId(row, vehicles.value), accidentTime: toShanghaiDateTime(row.accidentTime),
    estimatedCost: row.estimatedCost ?? 0
  })
  dialogVisible.value = true
}

const handleSave = async () => {
  if (saving.value) return
  saving.value = true
  try {
    const payload = accidentPayload(accidentForm, vehicles.value, isEdit.value)
    if (isEdit.value) {
      await accidentsApi.update(accidentForm.id, payload)
      ElMessage.success('更新成功')
    } else {
      await accidentsApi.create(payload)
      ElMessage.success('记录成功')
    }
    dialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '操作失败'))
  } finally {
    saving.value = false
  }
}

const showDetailDialog = (row) => {
  selectedAccident.value = row
  detailDialogVisible.value = true
}

const handleInsurance = async (row) => {
  try {
    await accidentsApi.update(row.id, { insuranceProcessed: true })
    ElMessage.success('保险理赔已记录')
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '操作失败'))
  }
}

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm('确定要删除该事故记录吗？', '删除确认', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await accidentsApi.delete(row.id)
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
    const [res, vehiclesRes] = await Promise.all([accidentsApi.getAll(), vehiclesApi.getAll()])
    vehicles.value = vehiclesRes.data || []
    if (res.success) {
      accidents.value = res.data || []
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '事故记录加载失败'))
  }
}

onMounted(() => {
  refreshData()
})
</script>
