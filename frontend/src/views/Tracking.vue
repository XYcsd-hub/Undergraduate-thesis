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
        <div class="stat-label">移动中车辆</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ parkedCount }}</div>
        <div class="stat-label">停放中车辆</div>
      </div>
    </div>

    <el-alert
      title="校内运营区域"
      type="success"
      :closable="false"
      style="margin-bottom: 20px;">
      <template #default>
        所有车辆仅限在<strong>四川大学锦江学院</strong>范围内使用，超出校园边界将自动告警。
      </template>
    </el-alert>

    <div class="table-container">
      <div class="card-header">
        <h3>校园地图 - 四川大学锦江学院（校内运营区域）</h3>
      </div>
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
            <el-tag type="success">校内</el-tag>
          </span>
        </div>
      </div>
      <template #footer>
        <el-button @click="detailDialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="dispatching" :disabled="dispatching" @click="generateDispatchOrder(selectedVehicle)">生成调度单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import api from '@/api'

const vehicles = ref([])
const geofences = ref([])
const stations = ref([])
const parkingLots = ref([])
const detailDialogVisible = ref(false)
const selectedVehicle = ref(null)
const dispatching = ref(false)
const mapRef = ref(null)

let map = null
let vehicleMarkers = []
let parkingMarkers = []
let campusBoundary = null
let refreshTimer = null

const CAMPUS_CENTER = { lat: 30.2156, lng: 103.8714 }

const lowBatteryCount = computed(() => vehicles.value.filter(v => v.batteryLevel < 20).length)
const inMotionCount = computed(() => vehicles.value.filter(v => v.status === 'IN_USE').length)
const parkedCount = computed(() => vehicles.value.filter(v => v.status !== 'IN_USE').length)

const initMap = () => {
  if (typeof AMap === 'undefined') {
    ElMessage.error('地图加载失败，请刷新页面')
    return
  }

  map = new AMap.Map('map', {
    zoom: 19,
    center: [CAMPUS_CENTER.lng, CAMPUS_CENTER.lat],
    viewMode: '2D',
    mapStyle: 'amap://styles/light',
    features: ['bg', 'road', 'building', 'point']
  })

  map.on('complete', () => {
    console.log('地图加载完成')
    renderCampusBoundary()
    renderMarkers()
  })
}

const renderCampusBoundary = () => {
  if (!map) return
  if (campusBoundary) campusBoundary.setMap(null)

  const campusPath = [
    [103.8670, 30.2200],
    [103.8760, 30.2190],
    [103.8750, 30.2110],
    [103.8665, 30.2120]
  ]

  campusBoundary = new AMap.Polygon({
    path: campusPath,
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

  parkingMarkers.forEach(m => m.setMap(null))
  parkingMarkers = []

  parkingLots.value.forEach(p => {
    if (p.latitude == null || p.longitude == null || p.latitude === '' || p.longitude === '') return
    const available = p.totalSpaces - (p.occupiedSpaces || 0)
    const isFull = available <= 0
    const isLow = available <= p.totalSpaces * 0.2

    const markerContent = `
      <div class="parking-marker ${isFull ? 'full' : ''} ${isLow ? 'low' : ''}">
        <div class="parking-p">P</div>
      </div>
    `

    const marker = new AMap.Marker({
      position: [p.longitude, p.latitude],
      content: markerContent,
      offset: new AMap.Pixel(-25, -25),
      extData: p,
      zIndex: 50
    })

    marker.setMap(map)
    parkingMarkers.push(marker)
  })
}

const createVehicleMarker = (vehicle) => {
  const position = getVehiclePosition(vehicle)
  if (!position) return null
  
  console.log('创建车辆标记:', vehicle.vehicleNumber, position)
  
  const marker = new AMap.Marker({
    position: [position.lng, position.lat],
    title: `车辆: ${vehicle.vehicleNumber}\n电量: ${vehicle.batteryLevel}%\n停车点: ${getParkingLotName(vehicle.parkingLotId)}`,
    content: `
      <div class="vehicle-marker-amap ${vehicle.batteryLevel < 20 ? 'low-battery' : ''}">
        <div class="vehicle-name">${vehicle.vehicleNumber}</div>
        <div class="vehicle-battery">${vehicle.batteryLevel}%</div>
      </div>
    `,
    extData: vehicle,
    offset: new AMap.Pixel(-22, -22),
    zIndex: 100
  })

  marker.on('click', () => {
    showVehicleDetail(vehicle)
  })

  return marker
}

const getVehiclePosition = (vehicle) => {
  if (vehicle.latitude == null || vehicle.longitude == null || vehicle.latitude === '' || vehicle.longitude === '') return null
  const lat = Number(vehicle.latitude)
  const lng = Number(vehicle.longitude)
  return Number.isFinite(lat) && Number.isFinite(lng) && (lat !== 0 || lng !== 0) ? { lat, lng } : null
}

const renderMarkers = () => {
  if (!map) return

  console.log('=== 渲染标记 ===')
  console.log('停车点数据:', parkingLots.value)
  console.log('车辆数据:', vehicles.value)

  vehicleMarkers.forEach(m => m.setMap(null))
  vehicleMarkers = []

  renderParkingMarkers()

  vehicles.value.forEach(vehicle => {
    const marker = createVehicleMarker(vehicle)
    if (!marker) return
    marker.setMap(map)
    vehicleMarkers.push(marker)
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
  selectedVehicle.value = vehicle
  detailDialogVisible.value = true
}

const generateDispatchOrder = async (vehicle) => {
  if (!vehicle || dispatching.value) return
  dispatching.value = true
  try {
    const lot = parkingLots.value.find(item => String(item.id) === String(vehicle.parkingLotId))
    const sourceArea = vehicle.area || vehicle.sourceArea || lot?.name || undefined
    const response = await api.workOrders.create({
      type: 'DISPATCH', vehicleId: vehicle.id, vehicleNumber: vehicle.vehicleNumber,
      sourceArea, priority: 'NORMAL'
    })
    const orderNumber = response.data?.orderNumber || response.data?.workOrderNumber
    if (!orderNumber) throw new Error('工单已提交，但响应缺少工单编号')
    ElMessage.success(`调度单已创建：${orderNumber}`)
    detailDialogVisible.value = false
  } catch (error) {
    ElMessage.error(error.response?.data?.message || error.message || '调度单创建失败')
  } finally {
    dispatching.value = false
  }
}

const refreshData = async () => {
  try {
    const [vehiclesRes, geofencesRes, stationsRes, parkingRes] = await Promise.all([
      api.vehicles.getAll(),
      api.geofences.getAll(),
      api.stations.getAll(),
      api.parkingLots.getAll()
    ])


    if (vehiclesRes.success) vehicles.value = vehiclesRes.data || []
    if (geofencesRes.success) geofences.value = geofencesRes.data || []
    if (stationsRes.success) stations.value = stationsRes.data || []
    if (parkingRes.success) parkingLots.value = parkingRes.data || []

    if (map) {
      renderMarkers()
    }
  } catch (error) {
    ElMessage.error(error.response?.data?.message || error.message || '定位数据加载失败')
  }
}

onMounted(() => {
  nextTick(() => {
    setTimeout(() => {
      initMap()
    }, 500)

    refreshData()

    refreshTimer = setInterval(() => {
      refreshData()
    }, 30000)
  })
})

onUnmounted(() => {
  if (refreshTimer) clearInterval(refreshTimer)
  if (map) map.destroy()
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
