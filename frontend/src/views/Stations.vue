<template>
  <div class="stations">
    <div class="page-header">
      <h2>换电站管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="showAddDialog">
          <el-icon><Plus /></el-icon> 添加电站
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <div class="grid-container" style="margin-bottom: 20px;">
      <div class="stat-card">
        <div class="stat-value">{{ stations.length }}</div>
        <div class="stat-label">电站总数</div>
      </div>
    </div>

    <div class="table-container">
      <el-table :data="stations" stripe style="width: 100%">
        <el-table-column prop="stationName" label="电站名称" width="150" />
        <el-table-column prop="stationCode" label="电站编号" width="120" />
        <el-table-column prop="address" label="地址" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusTagType(row.status)">{{ getStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="totalSlots" label="总槽位" width="80" />
        <el-table-column prop="availableSlots" label="可用槽位" width="100">
          <template #default="{ row }">
            <span :class="{ 'text-danger': row.availableSlots === 0 }">{{ row.availableSlots }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="180">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="showEditDialog(row)">编辑</el-button>
            <el-button size="small" type="warning" @click="showStatusDialog(row)">状态</el-button>
            <el-button size="small" type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-row :gutter="20" style="margin-top: 20px;">
      <el-col :span="24">
        <div class="table-container">
          <div class="card-header">
            <h3>电站分布</h3>
          </div>
          <div class="map-container">
            <div class="map-grid"></div>
            <template v-for="station in stations" :key="station.id">
              <div
                v-if="getStationPosition(station)"
                class="station-marker"
                :style="{ left: getStationX(station) + '%', top: getStationY(station) + '%' }"
                @click="showStationDetail(station)"
              >
                <el-icon><OfficeBuilding /></el-icon>
              </div>
            </template>
            <el-empty v-if="stations.length && !stations.some(getStationPosition)" description="暂无电站定位信息" :image-size="70" />
          </div>
        </div>
      </el-col>
    </el-row>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" class="form-dialog">
      <el-form :model="stationForm" label-width="100px">
        <el-form-item label="电站名称">
          <el-input v-model="stationForm.stationName" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="stationForm.address" />
        </el-form-item>
        <el-form-item label="总槽位">
          <el-input-number v-model="stationForm.totalSlots" :min="1" />
        </el-form-item>
        <el-form-item label="纬度">
          <el-input-number v-model="stationForm.latitude" :min="-90" :max="90" :precision="6" :controls="false" placeholder="暂无定位可留空" />
        </el-form-item>
        <el-form-item label="经度">
          <el-input-number v-model="stationForm.longitude" :min="-180" :max="180" :precision="6" :controls="false" placeholder="暂无定位可留空" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="statusDialogVisible" title="修改电站状态" width="400px">
      <el-form :model="statusForm" label-width="100px">
        <el-form-item label="电站名称">
          <span>{{ statusForm.stationName }}</span>
        </el-form-item>
        <el-form-item label="新状态">
          <el-select v-model="statusForm.newStatus">
            <el-option label="正常" value="NORMAL" />
            <el-option label="维护中" value="MAINTENANCE" />
            <el-option label="满载" value="FULL" />
            <el-option label="关闭" value="CLOSED" />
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
import { OfficeBuilding } from '@element-plus/icons-vue'
import { stationsApi } from '@/features/energy/api'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'
import { stationPayload } from '@/features/energy/forms'

const stations = ref([])
const dialogVisible = ref(false)
const statusDialogVisible = ref(false)
const dialogTitle = ref('添加电站')
const isEdit = ref(false)
const saving = ref(false)

const newStationForm = () => ({
  id: null,
  stationName: '',
  address: '',
  totalSlots: 10,
  latitude: null,
  longitude: null
})
const stationForm = reactive(newStationForm())

const statusForm = reactive({
  id: null,
  stationName: '',
  newStatus: ''
})

const currentStationId = ref(null)

const getStatusTagType = (status) => {
  const types = { NORMAL: 'success', MAINTENANCE: 'warning', FULL: 'info', CLOSED: 'danger' }
  return types[status] || 'info'
}

const getStatusText = (status) => {
  const texts = { NORMAL: '正常', MAINTENANCE: '维护中', FULL: '满载', CLOSED: '关闭' }
  return texts[status] || status
}

const getStationPosition = (station) => station.latitude !== null && station.latitude !== undefined && station.latitude !== '' && station.longitude !== null && station.longitude !== undefined && station.longitude !== '' && Number.isFinite(Number(station.latitude)) && Number.isFinite(Number(station.longitude))

const getStationX = (station) => {
  return ((station.longitude + 180) % 360) / 360 * 100
}

const getStationY = (station) => {
  return (90 - station.latitude) / 180 * 100
}

const showStationDetail = (station) => {
  ElMessage.info(`电站: ${station.stationName}`)
}

const showAddDialog = () => {
  isEdit.value = false
  dialogTitle.value = '添加电站'
  resetForm(stationForm, newStationForm())
  dialogVisible.value = true
}

const showEditDialog = (row) => {
  isEdit.value = true
  dialogTitle.value = '编辑电站'
  resetForm(stationForm, newStationForm(), row)
  dialogVisible.value = true
}

const handleSave = async () => {
  if (saving.value) return
  saving.value = true
  try {
    const payload = stationPayload(stationForm)
    if (isEdit.value) {
      await stationsApi.update(stationForm.id, payload)
      ElMessage.success('更新成功')
    } else {
      await stationsApi.create(payload)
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
    stationName: row.stationName,
    newStatus: ''
  })
  statusDialogVisible.value = true
}

const handleStatusChange = async () => {
  if (saving.value) return
  saving.value = true
  try {
    if (!statusForm.newStatus) throw new Error('请选择新状态')
    await stationsApi.updateStatus(statusForm.id, statusForm.newStatus)
    ElMessage.success('状态更新成功')
    statusDialogVisible.value = false
    refreshData()
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '操作失败'))
  } finally {
    saving.value = false
  }
}

const handleDelete = async (row) => {
  try {
    await ElMessageBox.confirm(`确定删除电站 ${row.stationName}?`, '提示', { type: 'warning' })
    await stationsApi.delete(row.id)
    ElMessage.success('删除成功')
    refreshData()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(getErrorMessage(error, '删除失败'))
  }
}

const refreshData = async () => {
  try {
    const res = await stationsApi.getAll()
    if (res.success) {
      stations.value = res.data || []
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '电站数据加载失败'))
  }
}

onMounted(() => {
  refreshData()
})
</script>

<style scoped>
.text-danger {
  color: #f56c6c;
  font-weight: bold;
}

.station-marker {
  position: absolute;
  width: 36px;
  height: 36px;
  background: #67c23a;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  cursor: pointer;
  transform: translate(-50%, -50%);
  box-shadow: 0 2px 8px rgba(103, 194, 58, 0.5);
  font-size: 18px;
}

.station-marker:hover {
  transform: translate(-50%, -50%) scale(1.2);
}
</style>
