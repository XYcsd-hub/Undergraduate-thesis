<template>
  <div class="tracking">
    <div class="page-header">
      <h2>实时定位</h2>
      <el-button @click="refreshData">
        <el-icon><Refresh /></el-icon> 刷新位置
      </el-button>
    </div>

    <div class="grid-container" style="margin-bottom: 20px;">
      <div class="stat-card">
        <div class="stat-value">{{ vehicles.length }}</div>
        <div class="stat-label">车辆总数</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ lowBatteryCount }}</div>
        <div class="stat-label">低电量车辆</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ inMotionCount }}</div>
        <div class="stat-label">在用车辆</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ missingLocationCount }}</div>
        <div class="stat-label">暂无定位车辆</div>
      </div>
    </div>

    <el-alert
      title="校内运营区域"
      type="success"
      :closable="false"
      style="margin-bottom: 20px;">
      <template #default>
        地图显示已上报的定位；<strong>四川大学锦江学院</strong>校园边界供查看，未上报定位的车辆不显示地图标记。
      </template>
    </el-alert>

    <div class="table-container">
      <div class="card-header">
        <h3>校园地图 - 四川大学锦江学院（校内运营区域）</h3>
      </div>
      <MapStatus :state="mapState" data-map-panel="tracking" @retry="startMap" />
      <div id="map" ref="mapRef"></div>

      <div class="map-legend">
        <div class="legend-item">
          <span class="legend-dot vehicle"></span>
          <span>电动车</span>
        </div>
        <div class="legend-item">
          <span class="legend-dot low-battery"></span>
          <span>低电量</span>
        </div>
        <div class="legend-item">
          <span class="legend-dot parking"></span>
          <span>停车点</span>
        </div>
        <div class="legend-item">
          <span class="legend-dot campus"></span>
          <span>校园边界</span>
        </div>
      </div>
    </div>

    <el-dialog v-model="detailDialogVisible" title="车辆详情" width="500px">
      <div class="detail-section" v-if="selectedVehicle">
        <h4>基本信息</h4>
        <div class="detail-row">
          <span class="detail-label">车辆编号:</span>
          <span class="detail-value">{{ selectedVehicle.vehicleNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">停车点:</span>
          <span class="detail-value">{{ getParkingLotName(selectedVehicle.parkingLotId) }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">状态:</span>
          <span class="detail-value">
            <el-tag :type="getStatusType(selectedVehicle.status)">{{ getStatusText(selectedVehicle.status) }}</el-tag>
          </span>
        </div>
        <div class="detail-row">
          <span class="detail-label">电量:</span>
          <span class="detail-value">
            <el-tag type="info">{{ selectedVehicle.batteryLevel }}%</el-tag>
          </span>
        </div>
        <div class="detail-row">
          <span class="detail-label">定位:</span>
          <span class="detail-value">{{ getVehiclePosition(selectedVehicle) ? `${selectedVehicle.latitude}, ${selectedVehicle.longitude}` : '暂无定位' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">使用区域:</span>
          <span class="detail-value">
            <el-tag type="info">{{ getVehiclePosition(selectedVehicle) ? '坐标已上报' : '暂无定位' }}</el-tag>
          </span>
        </div>
      </div>
      <el-form v-if="isAdmin && selectedVehicle" label-width="100px">
        <el-form-item label="目标停车点">
          <el-select v-model="dispatchTargetId" placeholder="选择调度目标">
            <el-option v-for="lot in parkingLots.filter(item => String(item.id) !== String(selectedVehicle.parkingLotId))" :key="lot.id" :label="lot.name" :value="lot.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="detailDialogVisible = false">关闭</el-button>
        <el-button v-if="isAdmin" type="primary" :loading="dispatching" :disabled="dispatching" @click="generateDispatchOrder(selectedVehicle)">生成调度单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { workOrdersApi } from '@/features/operations/api'
import { vehiclesApi, parkingLotsApi } from '@/features/fleet/api'
import { currentUser } from '@/features/accounts/session'
import { createLifetime, createMarker, getPosition, loadAMap, markerContent, removeMarkers, subscribeAMapErrors, watchMapInitialization } from '@/shared/maps'
import { CAMPUS_CENTER, CAMPUS_PATH } from '@/features/fleet/mapConfig'
import MapStatus from '@/shared/maps/MapStatus.vue'
import { createMapController, safelyDestroyMap, safelyRemoveMarkers } from '@/shared/maps/controller'

const vehicles = ref([])
const parkingLots = ref([])
const detailDialogVisible = ref(false)
const selectedVehicle = ref(null)
const dispatching = ref(false)
const dispatchTargetId = ref(null)
const isAdmin = computed(() => currentUser.value?.role === 'admin')
const mapRef = ref(null)
const mapState = ref({ phase: 'loading', kind: 'loading', message: '' })

let map = null
let vehicleMarkers = []
let parkingMarkers = []
let campusBoundary = null
const lifetime = createLifetime()
const mapController = createMapController({ state: mapState, lifetime, makeLifetime: createLifetime, load: loadAMap,
  subscribe: subscribeAMapErrors, watch: watchMapInitialization, cleanup: () => resetMap() })
let refreshing = false

const lowBatteryCount = computed(() => vehicles.value.filter(v => v.batteryLevel < 20).length)
const inMotionCount = computed(() => vehicles.value.filter(v => v.status === 'IN_USE').length)
const missingLocationCount = computed(() => vehicles.value.filter(v => !getPosition(v)).length)

const initMap = () => {
  map = new AMap.Map('map', {
    zoom: 19,
    center: [CAMPUS_CENTER.lng, CAMPUS_CENTER.lat],
    viewMode: '2D',
    mapStyle: 'amap://styles/light',
    features: ['bg', 'road', 'building', 'point']
  })

  mapController.track(map, () => {
    renderCampusBoundary()
    renderMarkers()
  })
}

const resetMap = () => {
  safelyRemoveMarkers(vehicleMarkers, removeMarkers)
  safelyRemoveMarkers(parkingMarkers, removeMarkers)
  vehicleMarkers = []
  parkingMarkers = []
  safelyDestroyMap(map)
  map = null
  campusBoundary = null
  mapRef.value?.replaceChildren()
}

const startMap = () => mapController.start(initMap)

const renderCampusBoundary = () => {
  if (!map) return
  if (campusBoundary) campusBoundary.setMap(null)

  campusBoundary = new AMap.Polygon({
    path: CAMPUS_PATH,
    borderWeight: 3,
    strokeColor: '#67c23a',
    strokeOpacity: 0.8,
    fillColor: 'rgba(103, 194, 58, 0.15)',
    strokeWeight: 3,
    fillOpacity: 0.15,
    zIndex: 1
  })

  campusBoundary.setMap(map)

  const label = new AMap.Text({
    text: '四川大学锦江学院\n校内运营区域',
    anchor: 'center',
    draggable: false,
    cursor: 'pointer',
    style: {
      'background-color': 'rgba(103, 194, 58, 0.2)',
      'border': '2px solid #67c23a',
      'border-radius': '8px',
      'padding': '10px 15px',
      'font-size': '14px',
      'color': '#67c23a',
      'font-weight': 'bold',
      'text-align': 'center'
    },
    position: [CAMPUS_CENTER.lng, CAMPUS_CENTER.lat]
  })

  label.setMap(map)
}

const renderParkingMarkers = () => {
  if (!map) return

  removeMarkers(parkingMarkers)
  parkingMarkers = []

  parkingLots.value.forEach(p => {
    const position = getPosition(p)
    if (!position) return
    const available = p.totalSpaces - (p.occupiedSpaces || 0)
    const isFull = available <= 0
    const isLow = available <= p.totalSpaces * 0.2

    const marker = createMarker(AMap, {
      position: [position.lng, position.lat],
      content: markerContent(`parking-marker ${isFull ? 'full' : isLow ? 'low' : ''}`, [{ className: 'parking-p', text: 'P' }]),
      offset: new AMap.Pixel(-25, -25),
      extData: p,
      zIndex: 50
    })

    parkingMarkers.push(marker)
    marker.setMap(map)
  })
}

const createVehicleMarker = (vehicle) => {
  const position = getVehiclePosition(vehicle)
  if (!position) return null
  
  const marker = createMarker(AMap, {
    position: [position.lng, position.lat],
    title: `车辆: ${vehicle.vehicleNumber}\n电量: ${vehicle.batteryLevel}%\n停车点: ${getParkingLotName(vehicle.parkingLotId)}`,
    content: markerContent(`vehicle-marker-amap ${vehicle.batteryLevel < 20 ? 'low-battery' : ''}`, [{ className: 'vehicle-name', text: vehicle.vehicleNumber }, { className: 'vehicle-battery', text: `${vehicle.batteryLevel ?? '-'}%` }]),
    extData: vehicle,
    offset: new AMap.Pixel(-22, -22),
    zIndex: 100
  }, () => mapController.render(() => showVehicleDetail(vehicle)))

  return marker
}

const getVehiclePosition = getPosition

const renderMarkers = () => {
  if (!map) return

  removeMarkers(vehicleMarkers)
  vehicleMarkers = []

  renderParkingMarkers()

  vehicles.value.forEach(vehicle => {
    const marker = createVehicleMarker(vehicle)
    if (!marker) return
    vehicleMarkers.push(marker)
    marker.setMap(map)
  })
}

const getStatusType = (status) => {
  const types = { IN_USE: 'success', MAINTENANCE: 'primary', FAULT: 'danger', SCRAPPED: 'info' }
  return types[status] || 'info'
}

const getStatusText = (status) => {
  const texts = { IN_USE: '在用', MAINTENANCE: '运维', FAULT: '故障', SCRAPPED: '报废' }
  return texts[status] || status
}

const getParkingLotName = (parkingLotId) => {
  if (parkingLotId == null) return '-'
  const lot = parkingLots.value.find(p => String(p.id) === String(parkingLotId))
  return lot ? lot.name : '-'
}

const showVehicleDetail = (vehicle) => {
  dispatchTargetId.value = null
  selectedVehicle.value = vehicle
  detailDialogVisible.value = true
}

const generateDispatchOrder = async (vehicle) => {
  if (!isAdmin.value || !vehicle || dispatching.value) return
  if (!vehicle.parkingLotId || !dispatchTargetId.value) {
    ElMessage.warning('车辆须有关联的原停车点，并请选择目标停车点')
    return
  }
  dispatching.value = true
  try {
    const response = await workOrdersApi.create({
      type: 'DISPATCH', vehicleId: vehicle.id, vehicleNumber: vehicle.vehicleNumber,
      sourceParkingLotId: vehicle.parkingLotId, targetParkingLotId: dispatchTargetId.value, priority: 'NORMAL'
    })
    if (!lifetime.active) return
    const orderNumber = response.data?.orderNumber || response.data?.workOrderNumber
    if (!orderNumber) throw new Error('工单已提交，但响应缺少工单编号')
    ElMessage.success(`调度单已创建：${orderNumber}`)
    detailDialogVisible.value = false
  } catch (error) {
    if (lifetime.active) ElMessage.error(error.response?.data?.message || error.message || '调度单创建失败')
  } finally {
    dispatching.value = false
  }
}

const refreshData = async () => {
  if (!lifetime.active || refreshing) return
  refreshing = true
  try {
    const [vehiclesRes, parkingRes] = await Promise.all([
      vehiclesApi.getAll(),
      parkingLotsApi.getAll()
    ])
    if (!lifetime.active) return
    if (vehiclesRes.success) vehicles.value = vehiclesRes.data || []
    if (parkingRes.success) parkingLots.value = parkingRes.data || []

    if (map) {
      mapController.render(renderMarkers)
    }
  } catch (error) {
    if (lifetime.active) ElMessage.error(error.response?.data?.message || error.message || '定位数据加载失败')
  } finally {
    refreshing = false
  }
}

onMounted(async () => {
  await nextTick()
  if (!lifetime.active) return
  startMap()
  refreshData()
  lifetime.listen(window, 'resize', () => mapController.render(() => map?.resize()))
  lifetime.interval(refreshData, 30000)
})

onUnmounted(() => {
  lifetime.dispose()
})
</script>

<style scoped>
#map {
  width: 100%;
  height: 500px;
}

.map-legend {
  display: flex;
  gap: 20px;
  padding: 15px;
  border-top: 1px solid #e4e8ed;
  margin-top: 10px;
}

.legend-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
}

.legend-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
}

.legend-dot.vehicle { background: #409EFF; }
.legend-dot.low-battery { background: #f56c6c; }
.legend-dot.parking { background: #e6a23c; }
.legend-dot.campus { background: transparent; border: 2px solid #67c23a; }
</style>

<style>
.parking-marker {
  width: 50px;
  height: 50px;
  background: #e6a23c;
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: white;
  box-shadow: 0 4px 12px rgba(230, 162, 60, 0.5);
  cursor: pointer;
  transition: transform 0.2s;
  border: 3px solid white;
}

.parking-marker:hover {
  transform: scale(1.1);
}

.parking-marker.full {
  background: #f56c6c;
  box-shadow: 0 4px 12px rgba(245, 108, 108, 0.5);
}

.parking-marker.low {
  background: #e6a23c;
  box-shadow: 0 4px 12px rgba(230, 162, 60, 0.5);
}

.parking-p {
  font-size: 26px;
  font-weight: bold;
  text-align: center;
}

.vehicle-marker-amap {
  width: 44px;
  height: 44px;
  background: #409EFF;
  border-radius: 50%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: white;
  box-shadow: 0 4px 12px rgba(64, 158, 255, 0.5);
  cursor: pointer;
  transition: transform 0.2s;
  border: 3px solid white;
}

.vehicle-marker-amap.low-battery {
  background: #f56c6c;
  box-shadow: 0 4px 12px rgba(245, 108, 108, 0.5);
}

.vehicle-marker-amap:hover {
  transform: scale(1.1);
}

.vehicle-name {
  font-size: 10px;
  font-weight: bold;
  text-align: center;
}

.vehicle-battery {
  font-size: 9px;
  font-weight: 600;
}
</style>
