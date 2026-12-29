<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { UploadFile } from 'element-plus'

import { apiGet, apiPost, apiUpload, getErrorMessage } from '@/api/http'
import CampusMap from '@/components/map/CampusMap.vue'
import type {
  AreaMap,
  AreaVO,
  FaultReportVO,
  FileVO,
  PageResult,
  RentalFinishVO,
  RentalVO,
  ReservationVO,
  VehicleLiveVO,
} from '@/types'

const activeTab = ref('vehicles')
const loading = ref(false)
const vehicles = ref<VehicleLiveVO[]>([])
const areas = ref<AreaVO[]>([])
const reservations = ref<ReservationVO[]>([])
const rentals = ref<RentalVO[]>([])
const faultReports = ref<FaultReportVO[]>([])
const faultPhotoFile = ref<File | null>(null)
let pollTimer: number | undefined

const faultForm = reactive({
  vehicleId: undefined as number | undefined,
  faultType: '',
  description: '',
  longitude: undefined as number | undefined,
  latitude: undefined as number | undefined,
})

const finishDialog = reactive({
  visible: false,
  rentalId: null as number | null,
  longitude: undefined as number | undefined,
  latitude: undefined as number | undefined,
})

const statusLabels: Record<string, string> = {
  AVAILABLE: '可用',
  RESERVED: '已预约',
  IN_USE: '使用中',
  FAULT: '故障',
  CHARGING: '充电中',
  MAINTENANCE: '维修中',
  DISABLED: '停用',
  ACTIVE: '有效',
  CANCELLED: '已取消',
  EXPIRED: '已过期',
  CONVERTED: '已转租车',
  IN_PROGRESS: '进行中',
  COMPLETED: '已完成',
  SUBMITTED: '已提交',
  IN_WORK_ORDER: '已转工单',
  CLOSED: '已关闭',
}

function statusText(status: string): string {
  return statusLabels[status] || status
}

const areaNames = computed(() => {
  const map = new Map<number, string>()
  for (const area of areas.value) {
    map.set(area.id, area.name)
  }
  return map
})

function areaName(id?: number | null): string {
  return id == null ? '-' : areaNames.value.get(id) || `区域 #${id}`
}

async function loadVehicles() {
  try {
    vehicles.value = await apiGet<VehicleLiveVO[]>('/vehicles/live')
  } catch (error) {
    vehicles.value = []
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadAreas() {
  try {
    const data = await apiGet<AreaMap>('/areas/map')
    areas.value = data.areas || []
  } catch {
    areas.value = []
  }
}

async function loadReservations() {
  try {
    const page = await apiGet<PageResult<ReservationVO>>('/reservations', { page: 1, size: 100 })
    reservations.value = page.list || []
  } catch {
    reservations.value = []
  }
}

async function loadRentals() {
  try {
    const page = await apiGet<PageResult<RentalVO>>('/rentals', { page: 1, size: 100 })
    rentals.value = page.list || []
  } catch {
    rentals.value = []
  }
}

async function loadFaultReports() {
  try {
    const page = await apiGet<PageResult<FaultReportVO>>('/fault-reports', { page: 1, size: 100 })
    faultReports.value = page.list || []
  } catch {
    faultReports.value = []
  }
}

async function refreshAll() {
  loading.value = true
  try {
    await Promise.all([
      loadAreas(),
      loadVehicles(),
      loadReservations(),
      loadRentals(),
      loadFaultReports(),
    ])
  } finally {
    loading.value = false
  }
}

async function reserve(vehicle: VehicleLiveVO) {
  try {
    await apiPost<ReservationVO>('/reservations', { vehicleId: vehicle.id })
    ElMessage.success(`已预约车辆 ${vehicle.vehicleNo}`)
    await Promise.all([loadVehicles(), loadReservations()])
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function startRental(vehicleId: number, reservationId?: number) {
  try {
    await apiPost<RentalVO>('/rentals', { vehicleId, reservationId })
    ElMessage.success('已开始用车')
    activeTab.value = 'rentals'
    await Promise.all([loadVehicles(), loadReservations(), loadRentals()])
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function cancelReservation(reservation: ReservationVO) {
  try {
    await apiPost<ReservationVO>(`/reservations/${reservation.id}/cancel`)
    ElMessage.success('预约已取消')
    await Promise.all([loadVehicles(), loadReservations()])
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openFinishDialog(rental: RentalVO) {
  const live = vehicles.value.find((item) => item.id === rental.vehicleId)
  const firstArea = areas.value.find((area) => area.centerLng != null && area.centerLat != null)
  finishDialog.visible = true
  finishDialog.rentalId = rental.id
  finishDialog.longitude = live?.longitude ?? firstArea?.centerLng ?? undefined
  finishDialog.latitude = live?.latitude ?? firstArea?.centerLat ?? undefined
}

async function submitFinish() {
  if (
    finishDialog.rentalId == null ||
    finishDialog.longitude == null ||
    finishDialog.latitude == null
  ) {
    ElMessage.warning('请填写归还位置的经度和纬度')
    return
  }
  try {
    const result = await apiPost<RentalFinishVO>(`/rentals/${finishDialog.rentalId}/finish`, {
      longitude: finishDialog.longitude,
      latitude: finishDialog.latitude,
    })
    ElMessage({
      type: result.withinAllowedArea ? 'success' : 'warning',
      message: result.message,
    })
    finishDialog.visible = false
    await Promise.all([loadVehicles(), loadRentals()])
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function onFaultPhotoChange(uploadFile: UploadFile) {
  faultPhotoFile.value = uploadFile.raw ?? null
}

function onFaultPhotoRemove() {
  faultPhotoFile.value = null
}

async function submitFault() {
  if (!faultForm.vehicleId || !faultForm.faultType.trim() || !faultForm.description.trim()) {
    ElMessage.warning('请选择车辆并填写故障类型和描述')
    return
  }
  try {
    let photoFileId: number | undefined
    if (faultPhotoFile.value) {
      const uploaded = await apiUpload<FileVO>('/files', faultPhotoFile.value)
      photoFileId = uploaded.id
    }
    await apiPost<FaultReportVO>('/fault-reports', {
      vehicleId: faultForm.vehicleId,
      faultType: faultForm.faultType.trim(),
      description: faultForm.description.trim(),
      longitude: faultForm.longitude,
      latitude: faultForm.latitude,
      photoFileId,
    })
    ElMessage.success('故障已上报')
    faultForm.faultType = ''
    faultForm.description = ''
    faultPhotoFile.value = null
    await loadFaultReports()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

onMounted(async () => {
  await refreshAll()
  pollTimer = window.setInterval(() => {
    if (!document.hidden) {
      void loadVehicles()
    }
  }, 5000)
})

onBeforeUnmount(() => {
  if (pollTimer) {
    window.clearInterval(pollTimer)
  }
})
</script>

<template>
  <div class="student-view" v-loading="loading">
    <div class="student-view__toolbar">
      <div>
        <h2>师生出行服务</h2>
        <p>查询车辆位置、预约用车、租还车和故障上报。</p>
      </div>
      <el-button type="primary" plain @click="refreshAll">刷新</el-button>
    </div>

    <el-card shadow="never" class="student-view__card">
      <template #header>校园地图（四川大学锦江学院）</template>
      <CampusMap :vehicles="vehicles" :areas="areas" />
    </el-card>

    <el-card shadow="never" class="student-view__card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="车辆与预约" name="vehicles">
          <el-table :data="vehicles" stripe>
            <el-table-column prop="vehicleNo" label="车辆编号" min-width="120" />
            <el-table-column label="状态" width="160">
              <template #default="{ row }">
                <el-tag :type="row.status === 'AVAILABLE' ? 'success' : 'info'">
                  {{ statusText(row.status) }}
                </el-tag>
                <el-tag v-if="row.stale" type="danger" class="stale-tag">位置失联</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="batteryLevel" label="电量" width="80" />
            <el-table-column label="所在区域" min-width="140">
              <template #default="{ row }">{{ areaName(row.currentAreaId) }}</template>
            </el-table-column>
            <el-table-column prop="locationUpdatedAt" label="位置更新时间" min-width="170" />
            <el-table-column prop="dataSource" label="数据来源" width="110" />
            <el-table-column label="操作" width="180" fixed="right">
              <template #default="{ row }">
                <template v-if="row.status === 'AVAILABLE'">
                  <el-button size="small" type="primary" @click="reserve(row)">预约</el-button>
                  <el-button size="small" @click="startRental(row.id)">直接用车</el-button>
                </template>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>
          <p class="student-view__tip">
            车辆位置为模拟/人工上报数据时会显示数据来源；地图未配置时不影响列表和预约。
          </p>
        </el-tab-pane>

        <el-tab-pane label="我的预约" name="reservations">
          <el-table :data="reservations" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'">
                  {{ statusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="reservedAt" label="预约时间" min-width="170" />
            <el-table-column prop="expiresAt" label="过期时间" min-width="170" />
            <el-table-column label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <template v-if="row.status === 'ACTIVE'">
                  <el-button
                    size="small"
                    type="primary"
                    @click="startRental(row.vehicleId, row.id)"
                  >
                    开始用车
                  </el-button>
                  <el-button size="small" @click="cancelReservation(row)">取消</el-button>
                </template>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="我的租还" name="rentals">
          <el-table :data="rentals" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 'IN_PROGRESS' ? 'warning' : 'info'">
                  {{ statusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="startTime" label="开始时间" min-width="170" />
            <el-table-column prop="endTime" label="结束时间" min-width="170" />
            <el-table-column label="操作" width="120" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-if="row.status === 'IN_PROGRESS'"
                  size="small"
                  type="warning"
                  @click="openFinishDialog(row)"
                >
                  结束用车
                </el-button>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="故障上报" name="fault">
          <el-form label-width="100px" class="student-view__form">
            <el-form-item label="车辆">
              <el-select v-model="faultForm.vehicleId" placeholder="选择车辆" filterable>
                <el-option
                  v-for="vehicle in vehicles"
                  :key="vehicle.id"
                  :label="`${vehicle.vehicleNo}（${statusText(vehicle.status)}）`"
                  :value="vehicle.id"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="故障类型">
              <el-input v-model="faultForm.faultType" placeholder="例如：刹车、车灯、电机" />
            </el-form-item>
            <el-form-item label="故障描述">
              <el-input
                v-model="faultForm.description"
                type="textarea"
                :rows="2"
                placeholder="请描述故障现象"
              />
            </el-form-item>
            <el-form-item label="位置（可选）">
              <el-space>
                <el-input-number
                  v-model="faultForm.longitude"
                  :precision="7"
                  :step="0.0001"
                  placeholder="经度"
                />
                <el-input-number
                  v-model="faultForm.latitude"
                  :precision="7"
                  :step="0.0001"
                  placeholder="纬度"
                />
              </el-space>
            </el-form-item>
            <el-form-item label="故障照片">
              <el-upload
                :auto-upload="false"
                :limit="1"
                accept="image/jpeg,image/png,image/webp"
                list-type="picture"
                :on-change="onFaultPhotoChange"
                :on-remove="onFaultPhotoRemove"
              >
                <el-button size="small">选择图片（可选，≤5MB）</el-button>
              </el-upload>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="submitFault">提交故障上报</el-button>
            </el-form-item>
          </el-form>
          <el-table :data="faultReports" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column prop="faultType" label="故障类型" min-width="110" />
            <el-table-column prop="description" label="描述" min-width="180" />
            <el-table-column label="状态" width="110">
              <template #default="{ row }">{{ statusText(row.status) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="finishDialog.visible" title="结束用车" width="460px">
      <el-form label-width="80px">
        <el-form-item label="经度">
          <el-input-number v-model="finishDialog.longitude" :precision="7" :step="0.0001" />
        </el-form-item>
        <el-form-item label="纬度">
          <el-input-number v-model="finishDialog.latitude" :precision="7" :step="0.0001" />
        </el-form-item>
      </el-form>
      <p class="student-view__tip">归还位置需在允许停车区域内；围栏外会记录违规告警。</p>
      <template #footer>
        <el-button @click="finishDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitFinish">确认结束</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.student-view {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.student-view__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.student-view__toolbar h2 {
  margin: 0 0 6px;
  font-size: 20px;
}

.student-view__toolbar p {
  margin: 0;
  color: #909399;
}

.student-view__card {
  border-radius: 8px;
}

.student-view__tip {
  margin: 10px 0 0;
  font-size: 12px;
  color: #909399;
}

.student-view__form {
  max-width: 680px;
}

.stale-tag {
  margin-left: 4px;
}
</style>
