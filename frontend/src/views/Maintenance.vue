<template>
  <div class="maintenance">
    <div class="page-header">
      <h2>维保管理</h2>
      <div class="action-buttons">
        <el-button type="success" @click="diagnosisVisible = true"><el-icon><MagicStick /></el-icon> AI 故障诊断</el-button>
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
        <el-option label="电池更换" value="BATTERY_REPLACEMENT" />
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
          <el-select v-model="maintenanceForm.vehicleId" placeholder="选择车辆" filterable style="width: 100%">
            <el-option v-for="vehicle in vehicles" :key="vehicle.id" :label="vehicle.vehicleNumber" :value="vehicle.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="维保类型">
          <el-select v-model="maintenanceForm.type">
            <el-option label="定期保养" value="REGULAR" />
            <el-option label="维修" value="REPAIR" />
            <el-option label="年检" value="INSPECTION" />
        <el-option label="电池更换" value="BATTERY_REPLACEMENT" />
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
          <el-date-picker v-model="maintenanceForm.maintenanceDate" type="date" value-format="YYYY-MM-DD" />
        </el-form-item>
        <el-form-item label="下次维保">
          <el-date-picker v-model="maintenanceForm.nextMaintenanceDate" type="date" value-format="YYYY-MM-DD" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleSave">保存</el-button>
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

    <el-dialog v-model="diagnosisVisible" title="AI 故障诊断" width="min(760px, calc(100vw - 32px))" destroy-on-close>
      <p>描述车辆故障现象，提交后获取排查建议。</p>
      <el-input v-model="diagnosisDescription" type="textarea" :rows="5" maxlength="2000" show-word-limit :disabled="diagnosing" placeholder="描述故障现象、发生时间或已尝试的操作" />
      <el-alert v-if="diagnosisError" :title="diagnosisError" type="error" :closable="false" show-icon style="margin-top: 12px" />
      <div v-if="diagnosisResult" class="diagnosis-result">
        <section v-for="section in diagnosisSections" :key="section.key">
          <h3>{{ section.title }}</h3>
          <ul v-if="section.items.length"><li v-for="(item, index) in section.items" :key="index">{{ item }}</li></ul>
          <p v-else>暂无补充内容</p>
        </section>
      </div>
      <template #footer>
        <el-button @click="diagnosisVisible = false">关闭</el-button>
        <el-button type="primary" :loading="diagnosing" :disabled="diagnosing" @click="startDiagnosis">开始诊断</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onUnmounted, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { MagicStick } from '@element-plus/icons-vue'
import { maintenanceApi } from '@/features/maintenance/api'
import { vehiclesApi } from '@/features/fleet/api'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'
import { maintenancePayload } from '@/features/maintenance/forms'
import { resolveVehicleId } from '@/features/fleet/forms'
import { toDateOnly } from '@/shared/forms/datetime'

const maintenanceRecords = ref([])
const vehicles = ref([])
const searchText = ref('')
const filterType = ref('')
const dialogVisible = ref(false)
const upcomingDialogVisible = ref(false)
const upcomingRecords = ref([])
const dialogTitle = ref('添加记录')
const isEdit = ref(false)
const diagnosisVisible = ref(false)
const diagnosisDescription = ref('')
const diagnosisResult = ref(null)
const diagnosisError = ref('')
const diagnosing = ref(false)
const saving = ref(false)
let diagnosisController = null
const diagnosisSections = computed(() => diagnosisResult.value ? [
  { key: 'possibleCauses', title: '可能原因', items: diagnosisResult.value.possibleCauses || [] },
  { key: 'troubleshootingSteps', title: '排查步骤', items: diagnosisResult.value.troubleshootingSteps || [] },
  { key: 'solutions', title: '处理方案', items: diagnosisResult.value.solutions || [] },
  { key: 'additionalInfo', title: '需要补充的信息', items: diagnosisResult.value.additionalInfo || [] }
] : [])

const startDiagnosis = async () => {
  const description = diagnosisDescription.value.trim()
  if (!description) {
    diagnosisError.value = '请先填写故障描述'
    return
  }
  if (diagnosing.value) return
  diagnosing.value = true
  diagnosisController = new AbortController()
  diagnosisError.value = ''
  diagnosisResult.value = null
  try {
    const response = await maintenanceApi.diagnose(description, diagnosisController.signal)
    diagnosisResult.value = response.data
  } catch (error) {
    if (error.code !== 'ERR_CANCELED') diagnosisError.value = getErrorMessage(error, '诊断失败，请稍后重试')
  } finally {
    diagnosing.value = false
  }
}

const newMaintenanceForm = () => ({
  id: null,
  vehicleId: null,
  type: 'REGULAR',
  description: '',
  cost: 0,
  operator: '',
  workshop: '',
  maintenanceDate: toDateOnly(new Date()),
  nextMaintenanceDate: null
})
const maintenanceForm = reactive(newMaintenanceForm())

const filteredRecords = computed(() => {
  return maintenanceRecords.value.filter(r => {
    const matchSearch = !searchText.value ||
      (r.vehicleNumber || '').includes(searchText.value)
    const matchType = !filterType.value || r.type === filterType.value
    return matchSearch && matchType
  })
})

const getTypeText = (type) => {
  const texts = {
    REGULAR: '定期保养',
    REPAIR: '维修',
    INSPECTION: '年检',
      BATTERY_REPLACEMENT: '电池更换',
    TIRE_REPLACEMENT: '轮胎更换',
    BRAKE_SERVICE: '刹车维修',
    OTHER: '其他'
  }
  return texts[type] || type
}

const formatDate = (date) => {
  if (!date) return '-'
  return new Date(date).toLocaleDateString('zh-CN', { timeZone: 'Asia/Shanghai' })
}

const showAddDialog = () => {
  isEdit.value = false
  dialogTitle.value = '添加记录'
  resetForm(maintenanceForm, newMaintenanceForm())
  dialogVisible.value = true
}

const showEditDialog = (row) => {
  isEdit.value = true
  dialogTitle.value = '编辑记录'
  resetForm(maintenanceForm, newMaintenanceForm(), {
    ...row, vehicleId: resolveVehicleId(row, vehicles.value), cost: row.cost ?? 0,
    maintenanceDate: toDateOnly(row.maintenanceDate), nextMaintenanceDate: toDateOnly(row.nextMaintenanceDate)
  })
  dialogVisible.value = true
}

const handleSave = async () => {
  if (saving.value) return
  saving.value = true
  try {
    const payload = maintenancePayload(maintenanceForm, vehicles.value)
    if (isEdit.value) {
      await maintenanceApi.update(maintenanceForm.id, payload)
      ElMessage.success('更新成功')
    } else {
      await maintenanceApi.create(payload)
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

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm(`确定删除此记录?`, '提示', { type: 'warning' })
    await maintenanceApi.delete(row.id)
    ElMessage.success('删除成功')
    refreshData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(getErrorMessage(error, '删除失败'))
  }
}

const showUpcomingDialog = async () => {
  try {
    const res = await maintenanceApi.getUpcoming()
    if (res.success) {
      upcomingRecords.value = res.data || []
    }
    upcomingDialogVisible.value = true
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '获取失败'))
  }
}

const refreshData = async () => {
  try {
    const [res, vehiclesRes] = await Promise.all([maintenanceApi.getAll(), vehiclesApi.getAll()])
    vehicles.value = vehiclesRes.data || []
    if (res.success) {
      maintenanceRecords.value = res.data || []
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '维保记录加载失败'))
  }
}

onMounted(() => {
  refreshData()
})

watch(diagnosisVisible, visible => { if (!visible) diagnosisController?.abort() })
onUnmounted(() => diagnosisController?.abort())
</script>

<style scoped>
.diagnosis-result { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; margin-top: 18px; }
.diagnosis-result section { padding: 14px; border: 1px solid var(--el-border-color-lighter); border-radius: 8px; overflow-wrap: anywhere; }
.diagnosis-result h3 { margin: 0 0 8px; font-size: 15px; }
@media (max-width: 640px) { .diagnosis-result { grid-template-columns: 1fr; } }
</style>
