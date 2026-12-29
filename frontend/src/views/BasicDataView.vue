<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadFile } from 'element-plus'

import { apiDownload, apiGet, apiPost, apiPut, apiUpload, getErrorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import type { AreaVO, BatteryVO, GeoPoint, ImportResultVO, PageResult, VehicleVO } from '@/types'

const auth = useAuthStore()
const loading = ref(false)
const areas = ref<AreaVO[]>([])
const vehicles = ref<VehicleVO[]>([])
const batteries = ref<BatteryVO[]>([])

const canReadAreas = computed(() => auth.hasPermission('area:read'))
const canManageAreas = computed(() => auth.hasPermission('area:manage'))
const canReadVehicles = computed(() => auth.hasPermission('vehicle:read'))
const canManageVehicles = computed(() => auth.hasPermission('vehicle:manage'))
const canUpdateVehicleStatus = computed(() => auth.hasPermission('vehicle:status:update'))
const canReadBatteries = computed(() => auth.hasPermission('battery:read'))
const canManageBatteries = computed(() => auth.hasPermission('battery:manage'))

const batteryStatuses = [
  { value: 'IDLE', label: '空闲' },
  { value: 'IN_USE', label: '使用中' },
  { value: 'CHARGING', label: '充电中' },
  { value: 'FAULT', label: '故障' },
  { value: 'RETIRED', label: '停用/报废' },
]

const areaTypes = [
  { value: 'STATION', label: '站点' },
  { value: 'PARKING', label: '允许停车区' },
  { value: 'NO_PARKING', label: '禁停区' },
  { value: 'CHARGING', label: '充电区' },
]

const areaDialog = reactive({
  visible: false,
  name: '',
  areaType: 'STATION',
  boundaryText: '',
  capacity: undefined as number | undefined,
})

const batteryDialog = reactive({
  visible: false,
  batteryNo: '',
  status: 'IDLE',
  batteryLevel: undefined as number | undefined,
  remark: '',
})

const vehicleDialog = reactive({
  visible: false,
  vehicleNo: '',
  areaId: undefined as number | undefined,
  batteryId: undefined as number | undefined,
})

const vehicleEditDialog = reactive({
  visible: false,
  vehicleId: null as number | null,
  vehicleNo: '',
  areaId: undefined as number | undefined,
  batteryId: undefined as number | undefined,
})

const areaNameMap = computed(() => new Map(areas.value.map((area) => [area.id, area.name])))
const batteryNameMap = computed(
  () => new Map(batteries.value.map((battery) => [battery.id, battery.batteryNo])),
)

function areaName(id?: number | null): string {
  return id == null ? '-' : areaNameMap.value.get(id) || `区域 #${id}`
}

function batteryName(id?: number | null): string {
  return id == null ? '-' : batteryNameMap.value.get(id) || `电池 #${id}`
}

function parseBoundary(text: string): GeoPoint[] | null {
  const pairs = text
    .split(/[;\n]+/)
    .map((item) => item.trim())
    .filter(Boolean)
  if (pairs.length < 3) {
    return null
  }
  const points: GeoPoint[] = []
  for (const pair of pairs) {
    const parts = pair.split(',').map((value) => Number(value.trim()))
    if (parts.length !== 2 || !Number.isFinite(parts[0]) || !Number.isFinite(parts[1])) {
      return null
    }
    points.push({ lng: parts[0]!, lat: parts[1]! })
  }
  return points
}

async function loadAreas() {
  if (!canReadAreas.value) {
    areas.value = []
    return
  }
  try {
    const page = await apiGet<PageResult<AreaVO>>('/areas', { page: 1, size: 100 })
    areas.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadVehicles() {
  if (!canReadVehicles.value) {
    vehicles.value = []
    return
  }
  try {
    const page = await apiGet<PageResult<VehicleVO>>('/vehicles', { page: 1, size: 100 })
    vehicles.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadBatteries() {
  if (!canReadBatteries.value) {
    batteries.value = []
    return
  }
  try {
    const page = await apiGet<PageResult<BatteryVO>>('/batteries', { page: 1, size: 100 })
    batteries.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadAll() {
  loading.value = true
  try {
    await Promise.all([loadAreas(), loadVehicles(), loadBatteries()])
  } finally {
    loading.value = false
  }
}

function openAreaDialog() {
  areaDialog.name = ''
  areaDialog.areaType = 'STATION'
  areaDialog.boundaryText = ''
  areaDialog.capacity = undefined
  areaDialog.visible = true
}

async function submitArea() {
  if (!areaDialog.name.trim()) {
    ElMessage.warning('请填写区域名称')
    return
  }
  const boundary = parseBoundary(areaDialog.boundaryText)
  if (!boundary) {
    ElMessage.warning('边界格式不正确，请按“经度,纬度”每行或分号分隔填写至少 3 个顶点')
    return
  }
  try {
    await apiPost<AreaVO>('/areas', {
      name: areaDialog.name.trim(),
      areaType: areaDialog.areaType,
      boundary,
      capacity: areaDialog.capacity,
    })
    ElMessage.success('区域已创建')
    areaDialog.visible = false
    await loadAreas()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function toggleAreaStatus(area: AreaVO) {
  try {
    await apiPut<AreaVO>(`/areas/${area.id}/status`, { status: area.status === 1 ? 0 : 1 })
    ElMessage.success(area.status === 1 ? '区域已停用' : '区域已启用')
    await loadAreas()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openBatteryDialog() {
  batteryDialog.batteryNo = ''
  batteryDialog.status = 'IDLE'
  batteryDialog.batteryLevel = undefined
  batteryDialog.remark = ''
  batteryDialog.visible = true
}

async function submitBattery() {
  if (!batteryDialog.batteryNo.trim()) {
    ElMessage.warning('请填写电池编号')
    return
  }
  try {
    await apiPost<BatteryVO>('/batteries', {
      batteryNo: batteryDialog.batteryNo.trim(),
      status: batteryDialog.status || undefined,
      batteryLevel: batteryDialog.batteryLevel,
      remark: batteryDialog.remark.trim() || undefined,
    })
    ElMessage.success('电池已创建')
    batteryDialog.visible = false
    await loadBatteries()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function startCharging(vehicle: VehicleVO) {
  try {
    await apiPost(`/vehicles/${vehicle.id}/charging/start`)
    ElMessage.success('已登记开始充电')
    await loadVehicles()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function endCharging(vehicle: VehicleVO) {
  try {
    const { value } = await ElMessageBox.prompt(
      '请输入充电完成后的电量（0-100，可留空）',
      '登记充电完成',
      {
        inputPattern: /^(\d{1,3})?$/,
        inputErrorMessage: '请输入 0-100 的整数',
      },
    )
    const level = value.trim() === '' ? undefined : Number(value)
    await apiPost(`/vehicles/${vehicle.id}/charging/end`, { batteryLevel: level })
    ElMessage.success('已登记充电完成')
    await loadVehicles()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

async function downloadTemplate(type: string) {
  try {
    const blob = await apiDownload(`/import/templates/${type}`)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `template-${type}.xlsx`
    link.click()
    URL.revokeObjectURL(url)
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function onImportFile(type: string, uploadFile: UploadFile) {
  if (!uploadFile.raw) return
  try {
    const result = await apiUpload<ImportResultVO>(`/import/${type}`, uploadFile.raw)
    const detail = result.errors.map((item) => `第 ${item.row} 行：${item.message}`).join('；')
    ElMessage({
      type: result.failed > 0 ? 'warning' : 'success',
      message: detail
        ? `导入完成：成功 ${result.success}，失败 ${result.failed}（${detail}）`
        : `导入完成：成功 ${result.success}`,
      duration: result.failed > 0 ? 8000 : 3000,
    })
    await loadAll()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function onVehicleImportChange(uploadFile: UploadFile) {
  void onImportFile('vehicle', uploadFile)
}

function onBatteryImportChange(uploadFile: UploadFile) {
  void onImportFile('battery', uploadFile)
}

function openVehicleDialog() {
  vehicleDialog.vehicleNo = ''
  vehicleDialog.areaId = undefined
  vehicleDialog.batteryId = undefined
  vehicleDialog.visible = true
}

async function submitVehicle() {
  if (!vehicleDialog.vehicleNo.trim()) {
    ElMessage.warning('请填写车辆编号')
    return
  }
  try {
    await apiPost<VehicleVO>('/vehicles', {
      vehicleNo: vehicleDialog.vehicleNo.trim(),
      currentAreaId: vehicleDialog.areaId,
      currentBatteryId: vehicleDialog.batteryId,
    })
    ElMessage.success('车辆已创建')
    vehicleDialog.visible = false
    await loadVehicles()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openVehicleEdit(vehicle: VehicleVO) {
  vehicleEditDialog.vehicleId = vehicle.id
  vehicleEditDialog.vehicleNo = vehicle.vehicleNo
  vehicleEditDialog.areaId = vehicle.currentAreaId ?? undefined
  vehicleEditDialog.batteryId = vehicle.currentBatteryId ?? undefined
  vehicleEditDialog.visible = true
}

async function submitVehicleEdit() {
  if (vehicleEditDialog.vehicleId == null) {
    return
  }
  try {
    await apiPut<VehicleVO>(`/vehicles/${vehicleEditDialog.vehicleId}`, {
      currentAreaId: vehicleEditDialog.areaId,
      currentBatteryId: vehicleEditDialog.batteryId,
    })
    ElMessage.success('车辆已更新')
    vehicleEditDialog.visible = false
    await loadVehicles()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

onMounted(async () => {
  await loadAll()
})
</script>

<template>
  <div class="basic-data" v-loading="loading">
    <div class="toolbar">
      <div>
        <h2>基础数据管理</h2>
        <p>维护站点/围栏、车辆和电池档案。</p>
      </div>
      <el-button type="primary" plain @click="loadAll">刷新</el-button>
    </div>

    <el-card shadow="never">
      <el-tabs>
        <el-tab-pane v-if="canReadAreas" label="站点与区域">
          <div class="pane-toolbar">
            <el-button v-if="canManageAreas" type="primary" @click="openAreaDialog"
              >新建区域</el-button
            >
          </div>
          <el-table :data="areas" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="name" label="名称" min-width="140" />
            <el-table-column label="类型" width="120">
              <template #default="{ row }">
                {{ areaTypes.find((item) => item.value === row.areaType)?.label || row.areaType }}
              </template>
            </el-table-column>
            <el-table-column prop="capacity" label="容量" width="80" />
            <el-table-column label="中心点" min-width="170">
              <template #default="{ row }">{{ row.centerLng }}, {{ row.centerLat }}</template>
            </el-table-column>
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'">{{
                  row.status === 1 ? '启用' : '停用'
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="110" fixed="right">
              <template #default="{ row }">
                <el-button
                  v-if="canManageAreas"
                  size="small"
                  :type="row.status === 1 ? 'danger' : 'success'"
                  @click="toggleAreaStatus(row)"
                >
                  {{ row.status === 1 ? '停用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
          <p class="tip">边界按 GCJ-02 坐标录入，创建后可在师生端/管理端地图上查看。</p>
        </el-tab-pane>

        <el-tab-pane v-if="canReadVehicles" label="车辆">
          <div class="pane-toolbar">
            <el-button v-if="canManageVehicles" type="primary" @click="openVehicleDialog"
              >新建车辆</el-button
            >
            <el-button v-if="canManageVehicles" @click="downloadTemplate('vehicle')"
              >下载车辆导入模板</el-button
            >
            <el-upload
              v-if="canManageVehicles"
              class="inline-upload"
              :show-file-list="false"
              :auto-upload="false"
              accept=".xlsx"
              :on-change="onVehicleImportChange"
            >
              <el-button>导入车辆 Excel</el-button>
            </el-upload>
          </div>
          <el-table :data="vehicles" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="vehicleNo" label="车辆编号" min-width="120" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 'AVAILABLE' ? 'success' : 'info'">{{
                  row.status
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="batteryLevel" label="电量" width="80" />
            <el-table-column label="当前电池" min-width="130">
              <template #default="{ row }">{{ batteryName(row.currentBatteryId) }}</template>
            </el-table-column>
            <el-table-column label="当前区域" min-width="140">
              <template #default="{ row }">{{ areaName(row.currentAreaId) }}</template>
            </el-table-column>
            <el-table-column prop="faultFlag" label="故障标记" width="90" />
            <el-table-column label="操作" width="230" fixed="right">
              <template #default="{ row }">
                <el-button v-if="canManageVehicles" size="small" @click="openVehicleEdit(row)"
                  >编辑</el-button
                >
                <template v-if="canUpdateVehicleStatus">
                  <el-button
                    v-if="row.status === 'AVAILABLE'"
                    size="small"
                    type="success"
                    @click="startCharging(row)"
                    >登记充电</el-button
                  >
                  <el-button
                    v-if="row.status === 'CHARGING'"
                    size="small"
                    type="warning"
                    @click="endCharging(row)"
                    >充电完成</el-button
                  >
                </template>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canReadBatteries" label="电池">
          <div class="pane-toolbar">
            <el-button v-if="canManageBatteries" type="primary" @click="openBatteryDialog"
              >新建电池</el-button
            >
            <el-button v-if="canManageBatteries" @click="downloadTemplate('battery')"
              >下载电池导入模板</el-button
            >
            <el-upload
              v-if="canManageBatteries"
              class="inline-upload"
              :show-file-list="false"
              :auto-upload="false"
              accept=".xlsx"
              :on-change="onBatteryImportChange"
            >
              <el-button>导入电池 Excel</el-button>
            </el-upload>
          </div>
          <el-table :data="batteries" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="batteryNo" label="电池编号" min-width="140" />
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                {{
                  batteryStatuses.find((item) => item.value === row.status)?.label ||
                  row.status ||
                  '-'
                }}
              </template>
            </el-table-column>
            <el-table-column prop="batteryLevel" label="电量" width="80" />
            <el-table-column prop="remark" label="备注" min-width="180" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="areaDialog.visible" title="新建区域" width="520px">
      <el-form label-width="100px">
        <el-form-item label="名称">
          <el-input v-model="areaDialog.name" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="areaDialog.areaType" style="width: 100%">
            <el-option
              v-for="item in areaTypes"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="边界坐标">
          <el-input
            v-model="areaDialog.boundaryText"
            type="textarea"
            :rows="4"
            placeholder="每行一个顶点：经度,纬度（至少 3 行，GCJ-02）"
          />
        </el-form-item>
        <el-form-item label="容量">
          <el-input-number v-model="areaDialog.capacity" :min="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="areaDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitArea">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="vehicleDialog.visible" title="新建车辆" width="480px">
      <el-form label-width="100px">
        <el-form-item label="车辆编号">
          <el-input v-model="vehicleDialog.vehicleNo" />
        </el-form-item>
        <el-form-item label="所在区域">
          <el-select v-model="vehicleDialog.areaId" clearable filterable style="width: 100%">
            <el-option v-for="area in areas" :key="area.id" :label="area.name" :value="area.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="当前电池">
          <el-select v-model="vehicleDialog.batteryId" clearable filterable style="width: 100%">
            <el-option
              v-for="battery in batteries"
              :key="battery.id"
              :label="battery.batteryNo"
              :value="battery.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="vehicleDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitVehicle">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="vehicleEditDialog.visible"
      :title="`编辑车辆：${vehicleEditDialog.vehicleNo}`"
      width="480px"
    >
      <el-form label-width="100px">
        <el-form-item label="所在区域">
          <el-select v-model="vehicleEditDialog.areaId" filterable style="width: 100%">
            <el-option v-for="area in areas" :key="area.id" :label="area.name" :value="area.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="当前电池">
          <el-select v-model="vehicleEditDialog.batteryId" filterable style="width: 100%">
            <el-option
              v-for="battery in batteries"
              :key="battery.id"
              :label="battery.batteryNo"
              :value="battery.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="vehicleEditDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitVehicleEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="batteryDialog.visible" title="新建电池" width="460px">
      <el-form label-width="90px">
        <el-form-item label="电池编号">
          <el-input v-model="batteryDialog.batteryNo" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="batteryDialog.status" style="width: 100%">
            <el-option
              v-for="item in batteryStatuses"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="电量">
          <el-input-number v-model="batteryDialog.batteryLevel" :min="0" :max="100" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="batteryDialog.remark" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="batteryDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitBattery">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.basic-data {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.toolbar h2 {
  margin: 0 0 6px;
  font-size: 20px;
}

.toolbar p,
.tip {
  margin: 0;
  color: #909399;
  font-size: 12px;
}

.pane-toolbar {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.inline-upload {
  display: inline-flex;
}

.tip {
  margin-top: 12px;
}
</style>
