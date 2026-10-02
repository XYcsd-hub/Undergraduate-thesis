<template>
  <div class="vehicles">
    <div class="page-header">
      <h2>车辆管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="showAddDialog">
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
            <el-button size="small" type="primary" @click="showEditDialog(row)">编辑</el-button>
            <el-button size="small" type="warning" @click="showStatusDialog(row)">改状态</el-button>
            <el-button size="small" @click="showHistoryDialog(row)">历史</el-button>
            <el-button size="small" type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" class="form-dialog">
      <el-form :model="vehicleForm" label-width="100px">
        <el-form-item label="车辆编号">
          <el-input v-model="vehicleForm.vehicleNumber" :disabled="isEdit" />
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
          <el-date-picker v-model="vehicleForm.deploymentTime" type="datetime" />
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
import api from '@/api'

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

const vehicleForm = reactive({
  vehicleNumber: '',
  deploymentTime: null,
  parkingLotId: null
})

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
  return new Date(date).toLocaleDateString('zh-CN')
}

const formatDateTime = (date) => {
  if (!date) return '-'
  return new Date(date).toLocaleString('zh-CN')
}

const refreshData = async () => {
  try {
    // 获取车辆数据
    const resVehicles = await api.vehicles.getAll()
    if (resVehicles.success) {
      vehicles.value = resVehicles.data || []
    }
    
    // 获取停车点数据
    const resParking = await api.parkingLots.getAll()
    if (resParking.success) {
      parkingLots.value = resParking.data || []
    }
  } catch (error) {
    ElMessage.error(error.response?.data?.message || error.message || '车辆数据加载失败')
  }
}

const showAddDialog = () => {
  isEdit.value = false
  dialogTitle.value = '添加车辆'
  Object.assign(vehicleForm, {
    id: null,
    vehicleNumber: '',
    deploymentTime: null,
    parkingLotId: null
  })
  dialogVisible.value = true
}

const showEditDialog = (row) => {
  isEdit.value = true
  dialogTitle.value = '编辑车辆'
  Object.assign(vehicleForm, { ...row })
  dialogVisible.value = true
}

const handleSave = async () => {
  if (saving.value) return
  saving.value = true
  try {
    if (isEdit.value) {
      await api.vehicles.update(vehicleForm.id, vehicleForm)
      ElMessage.success('更新成功')
    } else {
      await api.vehicles.create(vehicleForm)
      ElMessage.success('添加成功')
    }
    dialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(error.response?.data?.message || error.message || '操作失败')
  } finally {
    saving.value = false
  }
}

const showStatusDialog = (row) => {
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
  if (saving.value) return
  saving.value = true
  try {
    await api.vehicles.updateStatus(statusForm.id, statusForm.newStatus, statusForm.reason, 'admin')
    ElMessage.success('状态更新成功')
    statusDialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(error.response?.data?.message || error.message || '状态更新失败')
  } finally {
    saving.value = false
  }
}

const showHistoryDialog = async (row) => {
  try {
    const res = await api.vehicles.getHistory(row.id)
    if (res.success) {
      statusHistory.value = res.data || []
    }
    historyDialogVisible.value = true
  } catch (error) {
    ElMessage.error('获取历史记录失败')
  }
}

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm(`确定删除车辆 ${row.vehicleNumber}?`, '提示', {
      type: 'warning'
    })
    await api.vehicles.delete(row.id)
    ElMessage.success('删除成功')
    refreshData()
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error('删除失败')
    }
  }
}

const handleFilterChange = () => {
}

onMounted(() => {
  refreshData()
})
</script>
