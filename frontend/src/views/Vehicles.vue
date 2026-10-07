<template>
  <div class="vehicles">
    <div class="page-header">
      <h2>{{ isAdmin ? '车辆管理' : '车辆查询' }}</h2>
      <div class="action-buttons">
        <el-button v-if="isAdmin" type="primary" @click="showAddDialog">
          <el-icon><Plus /></el-icon> 添加车辆
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <div class="filter-bar">
      <el-input v-model="searchText" placeholder="搜索车辆编号" class="search-input" clearable />
      <el-select v-model="filterStatus" placeholder="状态筛选" clearable @change="handleFilterChange">
        <el-option label="全部" value="" />
        <el-option label="在用" value="IN_USE" />
        <el-option label="运维" value="MAINTENANCE" />
        <el-option label="故障" value="FAULT" />
        <el-option label="报废" value="SCRAPPED" />
      </el-select>
    </div>

    <div class="table-container">
      <el-table :data="filteredVehicles" stripe style="width: 100%">
        <el-table-column prop="vehicleNumber" label="车辆编号" width="120" />
        <el-table-column label="停车点" width="180">
          <template #default="{ row }">
            {{ getParkingLotName(row.parkingLotId) }}
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)">{{ getStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="batteryLevel" label="电量" width="120">
          <template #default="{ row }">
            <el-tag type="info">{{ row.batteryLevel }}%</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="deploymentTime" label="投放时间" width="120">
          <template #default="{ row }">
            {{ formatDate(row.deploymentTime) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="280">
          <template #default="{ row }">
            <el-button v-if="isAdmin" size="small" type="primary" @click="showEditDialog(row)">编辑</el-button>
            <el-button v-if="isAdmin" size="small" type="warning" @click="showStatusDialog(row)">改状态</el-button>
            <el-button size="small" @click="showHistoryDialog(row)">历史</el-button>
            <el-button v-if="isAdmin" size="small" type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" class="form-dialog">
      <el-form :model="vehicleForm" label-width="100px">
        <el-form-item label="车辆编号">
          <el-input v-model="vehicleForm.vehicleNumber" maxlength="64" />
        </el-form-item>
        <el-form-item label="停车点">
          <el-select v-model="vehicleForm.parkingLotId" placeholder="请选择停车点" style="width: 100%">
            <el-option 
              v-for="lot in parkingLots" 
              :key="lot.id" 
              :label="lot.name" 
              :value="lot.id" 
            />
          </el-select>
        </el-form-item>
        <el-form-item label="投放时间">
          <el-date-picker v-model="vehicleForm.deploymentTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ssZ" />
        </el-form-item>
        <el-form-item label="电量 (%)">
          <el-input-number v-model="vehicleForm.batteryLevel" :min="0" :max="100" />
        </el-form-item>
        <el-form-item label="纬度">
          <el-input-number v-model="vehicleForm.latitude" :min="-90" :max="90" :precision="6" :controls="false" placeholder="暂无定位可留空" />
        </el-form-item>
        <el-form-item label="经度">
          <el-input-number v-model="vehicleForm.longitude" :min="-180" :max="180" :precision="6" :controls="false" placeholder="暂无定位可留空" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="statusDialogVisible" title="修改车辆状态" width="400px">
      <el-form :model="statusForm" label-width="100px">
        <el-form-item label="车辆编号">
          <span>{{ statusForm.vehicleNumber }}</span>
        </el-form-item>
        <el-form-item label="当前状态">
          <el-tag :type="getStatusType(statusForm.oldStatus)">{{ getStatusText(statusForm.oldStatus) }}</el-tag>
        </el-form-item>
        <el-form-item label="新状态">
          <el-select v-model="statusForm.newStatus">
            <el-option label="在用" value="IN_USE" />
            <el-option label="运维" value="MAINTENANCE" />
            <el-option label="故障" value="FAULT" />
            <el-option label="报废" value="SCRAPPED" />
          </el-select>
        </el-form-item>
        <el-form-item label="变更原因">
          <el-input v-model="statusForm.reason" type="textarea" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="statusDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleStatusChange">确认变更</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="historyDialogVisible" title="状态变更历史" width="600px">
      <el-timeline>
        <el-timeline-item
          v-for="item in statusHistory"
          :key="item.id"
          :timestamp="formatDateTime(item.changeTime)"
          placement="top"
        >
          <el-card>
            <p><strong>变更:</strong> {{ item.oldStatus }} → {{ item.newStatus }}</p>
            <p v-if="item.changeReason"><strong>原因:</strong> {{ item.changeReason }}</p>
            <p><strong>操作人:</strong> {{ item.operator || '系统' }}</p>
          </el-card>
        </el-timeline-item>
      </el-timeline>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { vehiclesApi, parkingLotsApi } from '@/features/fleet/api'
import { currentUser } from '@/features/accounts/session'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'
import { toShanghaiDateTime } from '@/shared/forms/datetime'
import { vehiclePayload } from '@/features/fleet/forms'

const isAdmin = computed(() => currentUser.value?.role === 'admin')

const vehicles = ref([])
const parkingLots = ref([])
const searchText = ref('')
const filterStatus = ref('')

const dialogVisible = ref(false)
const statusDialogVisible = ref(false)
const historyDialogVisible = ref(false)
const isEdit = ref(false)
const saving = ref(false)
const dialogTitle = ref('添加车辆')

const newVehicleForm = () => ({ id: null, vehicleNumber: '', deploymentTime: null, parkingLotId: null, batteryLevel: 100, latitude: null, longitude: null })
const vehicleForm = reactive(newVehicleForm())

const statusForm = reactive({
  id: null,
  vehicleNumber: '',
  oldStatus: '',
  newStatus: '',
  reason: ''
})

const statusHistory = ref([])

const filteredVehicles = computed(() => {
  return vehicles.value.filter(v => {
    const matchSearch = !searchText.value ||
      v.vehicleNumber.includes(searchText.value)
    const matchStatus = !filterStatus.value || v.status === filterStatus.value
    return matchSearch && matchStatus
  })
})

const getParkingLotName = (parkingLotId) => {
  if (!parkingLotId) return '-'
  const lot = parkingLots.value.find(p => p.id === parkingLotId)
  return lot ? lot.name : '-'
}

const getStatusType = (status) => {
  const types = {
    IN_USE: 'success',
    MAINTENANCE: 'primary',
    FAULT: 'danger',
    SCRAPPED: 'info'
  }
  return types[status] || 'info'
}

const getStatusText = (status) => {
  const texts = {
    IN_USE: '在用',
    MAINTENANCE: '运维',
    FAULT: '故障',
    SCRAPPED: '报废'
  }
  return texts[status] || status
}

const formatDate = (date) => {
  if (!date) return '-'
  return new Date(date).toLocaleDateString('zh-CN', { timeZone: 'Asia/Shanghai' })
}

const formatDateTime = (date) => {
  if (!date) return '-'
  return new Date(date).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai' })
}

const refreshData = async () => {
  try {
    // 获取车辆数据
    const resVehicles = await vehiclesApi.getAll()
    if (resVehicles.success) {
      vehicles.value = resVehicles.data || []
    }
    
    // 获取停车点数据
    const resParking = await parkingLotsApi.getAll()
    if (resParking.success) {
      parkingLots.value = resParking.data || []
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '车辆数据加载失败'))
  }
}

const showAddDialog = () => {
  if (!isAdmin.value) return
  isEdit.value = false
  dialogTitle.value = '添加车辆'
  resetForm(vehicleForm, newVehicleForm())
  dialogVisible.value = true
}

const showEditDialog = (row) => {
  if (!isAdmin.value) return
  isEdit.value = true
  dialogTitle.value = '编辑车辆'
  resetForm(vehicleForm, newVehicleForm(), { ...row, deploymentTime: toShanghaiDateTime(row.deploymentTime) })
  dialogVisible.value = true
}

const handleSave = async () => {
  if (!isAdmin.value || saving.value) return
  saving.value = true
  try {
    const payload = vehiclePayload(vehicleForm)
    if (isEdit.value) {
      await vehiclesApi.update(vehicleForm.id, payload)
      ElMessage.success('更新成功')
    } else {
      await vehiclesApi.create(payload)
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
  if (!isAdmin.value) return
  Object.assign(statusForm, {
    id: row.id,
    vehicleNumber: row.vehicleNumber,
    oldStatus: row.status,
    newStatus: '',
    reason: ''
  })
  statusDialogVisible.value = true
}

const handleStatusChange = async () => {
  if (!isAdmin.value || saving.value) return
  saving.value = true
  try {
    if (!statusForm.newStatus) throw new Error('请选择新状态')
    await vehiclesApi.updateStatus(statusForm.id, statusForm.newStatus, statusForm.reason)
    ElMessage.success('状态更新成功')
    statusDialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '状态更新失败'))
  } finally {
    saving.value = false
  }
}

const showHistoryDialog = async (row) => {
  try {
    const res = await vehiclesApi.getHistory(row.id)
    if (res.success) {
      statusHistory.value = res.data || []
    }
    historyDialogVisible.value = true
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '获取历史记录失败'))
  }
}

const handleDelete = async (row) => {
  if (!isAdmin.value) return
  try {
    await ElMessageBox.confirm(`确定删除车辆 ${row.vehicleNumber}?`, '提示', {
      type: 'warning'
    })
    await vehiclesApi.delete(row.id)
    ElMessage.success('删除成功')
    refreshData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error, '删除失败'))
    }
  }
}

const handleFilterChange = () => {
}

onMounted(() => {
  refreshData()
})
</script>
