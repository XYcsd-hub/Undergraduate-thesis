<template>
  <div class="maintenance">
    <div class="page-header">
      <h2>维保管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="showAddDialog">
          <el-icon><Plus /></el-icon> 添加记录
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
        <el-button type="warning" @click="showUpcomingDialog">维保提醒</el-button>
      </div>
    </div>

    <div class="filter-bar">
      <el-input v-model="searchText" placeholder="搜索车辆编号" class="search-input" clearable />
      <el-select v-model="filterType" placeholder="类型筛选" clearable>
        <el-option label="全部" value="" />
        <el-option label="定期保养" value="REGULAR" />
        <el-option label="维修" value="REPAIR" />
        <el-option label="年检" value="INSPECTION" />
        <el-option label="轮胎更换" value="TIRE_REPLACEMENT" />
        <el-option label="刹车维修" value="BRAKE_SERVICE" />
        <el-option label="其他" value="OTHER" />
      </el-select>
    </div>

    <div class="table-container">
      <el-table :data="filteredRecords" stripe style="width: 100%">
        <el-table-column prop="vehicleNumber" label="车辆" width="120" />
        <el-table-column prop="type" label="类型" width="120">
          <template #default="{ row }">
            <el-tag>{{ getTypeText(row.type) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="描述" />
        <el-table-column prop="cost" label="费用" width="100">
          <template #default="{ row }">
            {{ row.cost ? '¥' + row.cost : '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="operator" label="操作人" width="100" />
        <el-table-column prop="workshop" label="维修点" width="120" />
        <el-table-column prop="maintenanceDate" label="维保日期" width="160">
          <template #default="{ row }">
            {{ formatDate(row.maintenanceDate) }}
          </template>
        </el-table-column>
        <el-table-column prop="nextMaintenanceDate" label="下次维保" width="160">
          <template #default="{ row }">
            {{ formatDate(row.nextMaintenanceDate) }}
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="180">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="showEditDialog(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" class="form-dialog">
      <el-form :model="maintenanceForm" label-width="100px">
        <el-form-item label="车辆编号">
          <el-input v-model="maintenanceForm.vehicleNumber" />
        </el-form-item>
        <el-form-item label="维保类型">
          <el-select v-model="maintenanceForm.type">
            <el-option label="定期保养" value="REGULAR" />
            <el-option label="维修" value="REPAIR" />
            <el-option label="年检" value="INSPECTION" />
            <el-option label="轮胎更换" value="TIRE_REPLACEMENT" />
            <el-option label="刹车维修" value="BRAKE_SERVICE" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="maintenanceForm.description" type="textarea" />
        </el-form-item>
        <el-form-item label="费用">
          <el-input-number v-model="maintenanceForm.cost" :min="0" />
        </el-form-item>
        <el-form-item label="操作人">
          <el-input v-model="maintenanceForm.operator" />
        </el-form-item>
        <el-form-item label="维修点">
          <el-input v-model="maintenanceForm.workshop" />
        </el-form-item>
        <el-form-item label="维保日期">
          <el-date-picker v-model="maintenanceForm.maintenanceDate" type="date" />
        </el-form-item>
        <el-form-item label="下次维保">
          <el-date-picker v-model="maintenanceForm.nextMaintenanceDate" type="date" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="upcomingDialogVisible" title="维保提醒" width="600px">
      <el-table :data="upcomingRecords" stripe>
        <el-table-column prop="vehicleNumber" label="车辆" width="120" />
        <el-table-column prop="type" label="类型">
          <template #default="{ row }">
            <el-tag>{{ getTypeText(row.type) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="描述" />
        <el-table-column prop="nextMaintenanceDate" label="计划日期">
          <template #default="{ row }">
            <el-tag type="warning">{{ formatDate(row.nextMaintenanceDate) }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import api from '@/api'
import { storage } from '@/store/storage'

const maintenanceRecords = ref([])
const searchText = ref('')
const filterType = ref('')
const dialogVisible = ref(false)
const upcomingDialogVisible = ref(false)
const upcomingRecords = ref([])
const dialogTitle = ref('添加记录')
const isEdit = ref(false)

const maintenanceForm = reactive({
  vehicleNumber: '',
  type: 'REGULAR',
  description: '',
  cost: 0,
  operator: '',
  workshop: '',
  maintenanceDate: null,
  nextMaintenanceDate: null
})

const filteredRecords = computed(() => {
  return maintenanceRecords.value.filter(r => {
    const matchSearch = !searchText.value ||
      r.vehicleNumber.includes(searchText.value)
    const matchType = !filterType.value || r.type === filterType.value
    return matchSearch && matchType
  })
})

const getTypeText = (type) => {
  const texts = {
    REGULAR: '定期保养',
    REPAIR: '维修',
    INSPECTION: '年检',
    TIRE_REPLACEMENT: '轮胎更换',
    BRAKE_SERVICE: '刹车维修',
    OTHER: '其他'
  }
  return texts[type] || type
}

const formatDate = (date) => {
  if (!date) return '-'
  return new Date(date).toLocaleDateString('zh-CN')
}

const showAddDialog = () => {
  isEdit.value = false
  dialogTitle.value = '添加记录'
  Object.assign(maintenanceForm, {
    vehicleNumber: '',
    type: 'REGULAR',
    description: '',
    cost: 0,
    operator: '',
    workshop: '',
    maintenanceDate: null,
    nextMaintenanceDate: null
  })
  dialogVisible.value = true
}

const showEditDialog = (row) => {
  isEdit.value = true
  dialogTitle.value = '编辑记录'
  Object.assign(maintenanceForm, { ...row })
  dialogVisible.value = true
}

const handleSave = async () => {
  try {
    if (isEdit.value) {
      await api.maintenance.update(maintenanceForm.id, maintenanceForm)
      ElMessage.success('更新成功')
    } else {
      await api.maintenance.create(maintenanceForm)
      ElMessage.success('添加成功')
    }
    dialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error('操作失败')
  }
}

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm(`确定删除此记录?`, '提示', { type: 'warning' })
    await api.maintenance.delete(row.id)
    ElMessage.success('删除成功')
    refreshData()
  } catch (error) {
    if (error !== 'cancel') ElMessage.error('删除失败')
  }
}

const showUpcomingDialog = async () => {
  try {
    const res = await api.maintenance.getUpcoming()
    if (res.success) {
      upcomingRecords.value = res.data || []
    }
    upcomingDialogVisible.value = true
  } catch (error) {
    ElMessage.error('获取失败')
  }
}

const refreshData = async () => {
  try {
    const res = await api.maintenance.getAll()
    if (res.success) {
      maintenanceRecords.value = res.data || []
      storage.save({ maintenanceRecords: maintenanceRecords.value })
    }
  } catch (error) {
    console.error('Failed to fetch maintenance records:', error)
  }
}

onMounted(() => {
  const savedData = storage.load()
  if (savedData.maintenanceRecords) maintenanceRecords.value = savedData.maintenanceRecords
  refreshData()
})
</script>