<template>
  <div class="workorders">
    <div class="page-header">
      <h2>运维工单管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="showAddDialog">
          <el-icon><Plus /></el-icon> 创建工单
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <div class="grid-container" style="margin-bottom: 20px;">
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('PENDING') }}</div>
        <div class="stat-label">待派单</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('ASSIGNED') }}</div>
        <div class="stat-label">已派单</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('EXECUTING') }}</div>
        <div class="stat-label">执行中</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ countByStatus('COMPLETED') }}</div>
        <div class="stat-label">已完成</div>
      </div>
    </div>

    <div class="filter-bar">
      <el-input v-model="searchText" placeholder="搜索工单号/车辆编号" class="search-input" clearable />
      <el-select v-model="filterStatus" placeholder="状态筛选" clearable>
        <el-option label="全部" value="" />
        <el-option label="待派单" value="PENDING" />
        <el-option label="已派单" value="ASSIGNED" />
        <el-option label="已接单" value="ACCEPTED" />
        <el-option label="执行中" value="EXECUTING" />
        <el-option label="已完成" value="COMPLETED" />
        <el-option label="异常" value="EXCEPTION" />
        <el-option label="已取消" value="CANCELLED" />
      </el-select>
      <el-select v-model="filterType" placeholder="类型筛选" clearable>
        <el-option label="全部" value="" />
        <el-option label="调度" value="DISPATCH" />
        <el-option label="换电" value="BATTERY_SWAP" />
        <el-option label="维保" value="MAINTENANCE" />
        <el-option label="违规处理" value="VIOLATION" />
        <el-option label="维修" value="REPAIR" />
        <el-option label="年检" value="INSPECTION" />
      </el-select>
    </div>

    <div class="table-container">
      <el-table :data="filteredWorkOrders" stripe style="width: 100%">
        <el-table-column prop="orderNumber" label="工单号" width="150" />
        <el-table-column prop="type" label="类型" width="100">
          <template #default="{ row }">
            <el-tag>{{ getTypeText(row.type) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusTagType(row.status)">{{ getStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="priority" label="优先级" width="80">
          <template #default="{ row }">
            <el-tag :type="row.priority === 'HIGH' ? 'danger' : 'info'" size="small">
              {{ row.priority === 'HIGH' ? '高' : '普通' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="vehicleNumber" label="车辆" width="100" />
        <el-table-column prop="personnelName" label="运维人员" width="100" />
        <el-table-column label="原停车点" width="120">
          <template #default="{ row }">
            {{ row.sourceArea || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="目标停车点" width="120">
          <template #default="{ row }">
            {{ row.targetArea || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="description" label="描述" />
        <el-table-column label="操作" fixed="right" width="300">
          <template #default="{ row }">
            <el-button v-if="row.status === 'PENDING'" size="small" type="primary" @click="showAssignDialog(row)">派单</el-button>
            <el-button v-if="row.status === 'ASSIGNED'" size="small" type="success" :disabled="mutating" @click="handleAccept(row)">接单</el-button>
            <el-button v-if="row.status === 'ACCEPTED'" size="small" type="warning" :disabled="mutating" @click="handleStart(row)">开始</el-button>
            <el-button v-if="row.status === 'EXECUTING'" size="small" type="success" @click="showCompleteDialog(row)">完成</el-button>
            <el-button v-if="['ASSIGNED', 'ACCEPTED', 'EXECUTING'].includes(row.status)" size="small" type="danger" :disabled="mutating" @click="handleException(row)">异常</el-button>
            <el-button v-if="['PENDING', 'ASSIGNED', 'ACCEPTED'].includes(row.status)" size="small" :disabled="mutating" @click="handleCancel(row)">取消</el-button>
            <el-button v-if="['COMPLETED', 'EXCEPTION', 'CANCELLED'].includes(row.status)" size="small" type="danger" plain @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" class="form-dialog">
      <el-form :model="workOrderForm" label-width="100px">
        <el-form-item label="工单类型">
          <el-select v-model="workOrderForm.type">
            <el-option label="调度" value="DISPATCH" />
            <el-option label="换电" value="BATTERY_SWAP" />
            <el-option label="维保" value="MAINTENANCE" />
            <el-option label="违规处理" value="VIOLATION" />
            <el-option label="维修" value="REPAIR" />
          </el-select>
        </el-form-item>
        <el-form-item label="车辆编号">
          <el-select v-model="workOrderForm.vehicleId" placeholder="选择车辆" filterable style="width: 100%" @change="handleVehicleChange">
            <el-option v-for="vehicle in vehicles" :key="vehicle.id" :label="vehicle.vehicleNumber" :value="vehicle.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="原停车点">
          <el-select v-model="workOrderForm.sourceParkingLotId" placeholder="选择原停车点" style="width: 100%">
            <el-option
              v-for="lot in parkingLots"
              :key="lot.id"
              :label="lot.name"
              :value="lot.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="目标停车点">
          <el-select v-model="workOrderForm.targetParkingLotId" placeholder="选择目标停车点" style="width: 100%">
            <el-option
              v-for="lot in parkingLots"
              :key="lot.id"
              :label="lot.name"
              :value="lot.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-radio-group v-model="workOrderForm.priority">
            <el-radio label="HIGH">高</el-radio>
            <el-radio label="NORMAL">普通</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="workOrderForm.description" type="textarea" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="mutating" :disabled="mutating" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="assignDialogVisible" title="分配运维人员" width="400px">
      <el-form :model="assignForm" label-width="100px">
        <el-form-item label="工单号">
          <span>{{ assignForm.orderNumber }}</span>
        </el-form-item>
        <el-form-item label="运维人员">
          <el-select v-model="assignForm.personnelId" placeholder="选择运维人员">
            <el-option
              v-for="p in availablePersonnel"
              :key="p.id"
              :label="p.name"
              :value="p.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="assignDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="mutating" :disabled="mutating" @click="handleAssign">确认分配</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="completeDialogVisible" title="完成工单" width="400px">
      <el-form :model="completeForm" label-width="100px">
        <el-form-item label="工单号">
          <span>{{ completeForm.orderNumber }}</span>
        </el-form-item>
        <el-form-item label="评价">
          <el-input v-model="completeForm.evaluation" type="textarea" />
        </el-form-item>
        <el-form-item label="评分">
          <el-rate v-model="completeForm.rating" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="completeDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="mutating" :disabled="mutating" @click="handleComplete">确认完成</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { workOrdersApi, personnelApi } from '@/features/operations/api'
import { parkingLotsApi, vehiclesApi } from '@/features/fleet/api'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'
import { workOrderPayload } from '@/features/operations/forms'

const workOrders = ref([])
const personnel = ref([])
const parkingLots = ref([])
const vehicles = ref([])
const searchText = ref('')
const mutating = ref(false)
const filterStatus = ref('')
const filterType = ref('')
const dialogVisible = ref(false)
const assignDialogVisible = ref(false)
const completeDialogVisible = ref(false)
const dialogTitle = ref('创建工单')

const newWorkOrderForm = () => ({
  type: 'DISPATCH',
  vehicleId: null,
  sourceParkingLotId: null,
  targetParkingLotId: null,
  priority: 'NORMAL',
  description: ''
})
const workOrderForm = reactive(newWorkOrderForm())

const assignForm = reactive({
  id: null,
  orderNumber: '',
  personnelId: null
})

const completeForm = reactive({
  id: null,
  orderNumber: '',
  evaluation: '',
  rating: 5
})

const filteredWorkOrders = computed(() => {
  return workOrders.value.filter(wo => {
    const matchSearch = !searchText.value ||
      wo.orderNumber.includes(searchText.value) ||
      (wo.vehicleNumber && wo.vehicleNumber.includes(searchText.value))
    const matchStatus = !filterStatus.value || wo.status === filterStatus.value
    const matchType = !filterType.value || wo.type === filterType.value
    return matchSearch && matchStatus && matchType
  })
})

const availablePersonnel = computed(() =>
  personnel.value.filter(p => p.status === 'AVAILABLE')
)

const countByStatus = (status) => {
  return workOrders.value.filter(wo => wo.status === status).length
}

const getTypeText = (type) => {
  const texts = {
    DISPATCH: '调度',
    BATTERY_SWAP: '换电',
    MAINTENANCE: '维保',
    VIOLATION: '违规处理',
    REPAIR: '维修',
    INSPECTION: '年检'
  }
  return texts[type] || type
}

const getStatusTagType = (status) => {
  const types = {
    PENDING: 'info',
    ASSIGNED: 'primary',
    ACCEPTED: 'warning',
    EXECUTING: 'success',
    COMPLETED: 'success',
    EXCEPTION: 'danger',
    CANCELLED: 'info'
  }
  return types[status] || 'info'
}

const getStatusText = (status) => {
  const texts = {
    PENDING: '待派单',
    ASSIGNED: '已派单',
    ACCEPTED: '已接单',
    EXECUTING: '执行中',
    COMPLETED: '已完成',
    EXCEPTION: '异常',
    CANCELLED: '已取消'
  }
  return texts[status] || status
}

const getParkingLotName = (parkingLotId) => {
  if (!parkingLotId) return '-'
  const lot = parkingLots.value.find(p => p.id === parkingLotId)
  return lot ? lot.name : parkingLotId
}

const showAddDialog = () => {
  dialogTitle.value = '创建工单'
  resetForm(workOrderForm, newWorkOrderForm())
  dialogVisible.value = true
}

const handleVehicleChange = (vehicleId) => {
  workOrderForm.sourceParkingLotId = vehicles.value.find(vehicle => vehicle.id === vehicleId)?.parkingLotId || null
}

const handleSave = async () => {
  if (mutating.value) return
  mutating.value = true
  try {
    const saveData = workOrderPayload(workOrderForm, vehicles.value)
    await workOrdersApi.create(saveData)
    ElMessage.success('工单创建成功')
    dialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '创建失败'))
  } finally {
    mutating.value = false
  }
}

const showAssignDialog = (row) => {
  Object.assign(assignForm, {
    id: row.id,
    orderNumber: row.orderNumber,
    personnelId: null
  })
  assignDialogVisible.value = true
}

const handleAssign = async () => {
  if (mutating.value) return
  mutating.value = true
  try {
    if (!assignForm.personnelId) throw new Error('请选择运维人员')
    await workOrdersApi.assign(assignForm.id, assignForm.personnelId)
    ElMessage.success('派单成功')
    assignDialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '派单失败'))
  } finally {
    mutating.value = false
  }
}

const handleAccept = async (row) => {
  if (mutating.value) return
  mutating.value = true
  try {
    await workOrdersApi.accept(row.id)
    ElMessage.success('已接单')
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '接单失败'))
  } finally {
    mutating.value = false
  }
}

const handleStart = async (row) => {
  if (mutating.value) return
  mutating.value = true
  try {
    await workOrdersApi.start(row.id)
    ElMessage.success('已开始执行')
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '操作失败'))
  } finally {
    mutating.value = false
  }
}

const showCompleteDialog = (row) => {
  Object.assign(completeForm, {
    id: row.id,
    orderNumber: row.orderNumber,
    evaluation: '',
    rating: 5
  })
  completeDialogVisible.value = true
}

const handleComplete = async () => {
  if (mutating.value) return
  mutating.value = true
  try {
    if (!Number.isInteger(completeForm.rating) || completeForm.rating < 1 || completeForm.rating > 5) throw new Error('请选择 1 至 5 星评分')
    await workOrdersApi.complete(completeForm.id, completeForm.evaluation, completeForm.rating)
    ElMessage.success('工单已完成')
    completeDialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '操作失败'))
  } finally {
    mutating.value = false
  }
}

const handleException = async (row) => {
  if (mutating.value) return
  try {
    const { value: reason } = await ElMessageBox.prompt('请输入异常原因', '异常处理', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      inputValidator: value => !!value?.trim() || '请输入异常原因'
    })
    mutating.value = true
    await workOrdersApi.exception(row.id, reason)
    ElMessage.success('已记录异常')
    refreshData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(getErrorMessage(error, '操作失败'))
  } finally {
    mutating.value = false
  }
}

const handleCancel = async (row) => {
  if (mutating.value) return
  try {
    await ElMessageBox.confirm('确定取消该工单吗？', '取消工单', { type: 'warning' })
    mutating.value = true
    await workOrdersApi.cancel(row.id)
    ElMessage.success('工单已取消')
    await refreshData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(getErrorMessage(error, '取消失败'))
  } finally {
    mutating.value = false
  }
}

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm('确定要删除该工单吗？', '删除确认', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await workOrdersApi.delete(row.id)
    ElMessage.success('工单删除成功')
    refreshData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error, '删除失败'))
    }
  }
}

const refreshData = async () => {
  try {
    const [ordersRes, personnelRes, parkingRes, vehiclesRes] = await Promise.all([
      workOrdersApi.getAll(),
      personnelApi.getAll(),
      parkingLotsApi.getAll(),
      vehiclesApi.getAll()
    ])

    if (ordersRes.success) workOrders.value = ordersRes.data || []
    if (personnelRes.success) personnel.value = personnelRes.data || []
    if (parkingRes.success) parkingLots.value = parkingRes.data || []
    if (vehiclesRes.success) vehicles.value = vehiclesRes.data || []

  } catch (error) {
    ElMessage.error(getErrorMessage(error, '工单数据加载失败'))
  }
}

onMounted(() => {

  refreshData()
})
</script>
