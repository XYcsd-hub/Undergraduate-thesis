<template>
  <div class="dashboard">
    <div class="page-header">
      <h2>数据大屏</h2>
      <el-button type="primary" @click="refreshData">
        <el-icon><Refresh /></el-icon> 刷新数据
      </el-button>
    </div>

    <div class="grid-container">
      <div class="stat-card">
        <div class="stat-value">{{ stats.totalVehicles || 0 }}</div>
        <div class="stat-label">车辆总数</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ stats.onlineVehicles || 0 }}</div>
        <div class="stat-label">在线车辆</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ stats.activeWorkOrders || 0 }}</div>
        <div class="stat-label">进行中工单</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ stats.pendingWorkOrders || 0 }}</div>
        <div class="stat-label">待处理工单</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ stats.violationCount || 0 }}</div>
        <div class="stat-label">违规次数</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ stats.accidentCount || 0 }}</div>
        <div class="stat-label">事故数量</div>
      </div>
    </div>

    <el-row :gutter="20">
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>车辆状态分布</h3>
          </div>
          <div ref="statusChartRef" class="chart-container"></div>
        </div>
      </el-col>
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>工单类型分布</h3>
          </div>
          <div ref="workOrderChartRef" class="chart-container"></div>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="20" style="margin-top: 20px;">
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>区域车辆分布</h3>
          </div>
          <div ref="areaChartRef" class="chart-container"></div>
        </div>
      </el-col>
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>违规类型分布</h3>
          </div>
          <div ref="violationChartRef" class="chart-container"></div>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="20" style="margin-top: 20px;">
      <el-col :span="24">
        <div class="table-container">
          <div class="card-header">
            <h3>实时车辆位置 - 四川大学锦江学院（校内运营区域）</h3>
          </div>
          <div id="dashboard-map" ref="mapRef"></div>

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
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import api from '@/api'

const stats = ref({
  totalVehicles: 0,
  onlineVehicles: 0,
  activeWorkOrders: 0,
  pendingWorkOrders: 0,
  violationCount: 0,
  accidentCount: 0,
  vehiclesByStatus: {},
  vehiclesByArea: {},
  workOrdersByType: {},
  violationsByType: {}
})

const vehicleList = ref([])
const parkingLots = ref([])
let statusChart = null
let workOrderChart = null
let areaChart = null
let violationChart = null
let map = null
let vehicleMarkers = []
let parkingMarkers = []
let campusBoundary = null
let refreshTimer = null

const statusChartRef = ref(null)
const workOrderChartRef = ref(null)
const areaChartRef = ref(null)
const violationChartRef = ref(null)
const mapRef = ref(null)

const CAMPUS_CENTER = { lat: 30.2156, lng: 103.8714 }

const refreshData = async () => {
  try {
    const [dashboardRes, vehiclesRes, parkingRes] = await Promise.all([
      api.dashboard.getStats(),
      api.vehicles.getAll(),
      api.parkingLots.getAll()
    ])

    if (dashboardRes.success) {
      stats.value = dashboardRes.data
    }

    if (vehiclesRes.success) {
      vehicleList.value = vehiclesRes.data || []
    }

    if (parkingRes.success) {
      parkingLots.value = parkingRes.data || []
    }

    updateCharts()
    updateMapMarkers()
  } catch (error) {
    ElMessage.error(error.response?.data?.message || error.message || '首页数据加载失败')
  }
}

const initMap = () => {
  if (typeof AMap === 'undefined') {
    console.error('AMap not loaded')
    return
  }

  map = new AMap.Map('dashboard-map', {
    zoom: 19,
    center: [CAMPUS_CENTER.lng, CAMPUS_CENTER.lat],
    viewMode: '2D',
    mapStyle: 'amap://styles/light',
    features: ['bg', 'road', 'building', 'point']
  })

  map.on('complete', () => {
    renderCampusBoundary()
    updateMapMarkers()
  })
}

const renderCampusBoundary = () => {
  if (!map) return

  if (campusBoundary) {
    campusBoundary.setMap(null)
  }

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

const getVehiclePosition = (vehicle) => {
  if (vehicle.parkingLotId != null) {
    const parkingLot = parkingLots.value.find(p => String(p.id) === String(vehicle.parkingLotId))
    if (parkingLot && parkingLot.latitude && parkingLot.longitude) {
      return { lat: parkingLot.latitude, lng: parkingLot.longitude }
    }
  }
  return CAMPUS_CENTER
}

const createVehicleMarker = (vehicle) => {
  const position = getVehiclePosition(vehicle)

  const marker = new AMap.Marker({
    position: [position.lng + 0.00015, position.lat + 0.00015],
    title: `车辆: ${vehicle.vehicleNumber}\n电量: ${vehicle.batteryLevel}%\n停车点: ${getParkingLotName(vehicle.parkingLotId)}`,
    content: `
      <div class="vehicle-marker-dashboard ${vehicle.batteryLevel < 20 ? 'low-battery' : ''}">
        <div class="vehicle-name">${vehicle.vehicleNumber}</div>
        <div class="vehicle-battery">${vehicle.batteryLevel}%</div>
      </div>
    `,
    extData: vehicle,
    offset: new AMap.Pixel(-22, -22),
    zIndex: 100
  })

  return marker
}

const getParkingLotName = (parkingLotId) => {
  if (parkingLotId == null) return '-'
  const lot = parkingLots.value.find(p => String(p.id) === String(parkingLotId))
  return lot ? lot.name : '-'
}

const updateMapMarkers = () => {
  if (!map) return

  vehicleMarkers.forEach(m => m.setMap(null))
  vehicleMarkers = []

  renderParkingMarkers()

  vehicleList.value.forEach(vehicle => {
    const marker = createVehicleMarker(vehicle)
    marker.setMap(map)
    vehicleMarkers.push(marker)
  })
}

const updateCharts = () => {
  if (stats.value.vehiclesByStatus) {
    const statusData = Object.entries(stats.value.vehiclesByStatus).map(([name, value]) => ({
      name,
      value
    }))
    statusChart?.setOption({
      series: [{ data: statusData }]
    })
  }

  if (stats.value.workOrdersByType) {
    const workOrderData = Object.entries(stats.value.workOrdersByType).map(([name, value]) => ({
      name,
      value
    }))
    workOrderChart?.setOption({
      series: [{ data: workOrderData }]
    })
  }

  if (stats.value.vehiclesByArea) {
    const areaData = Object.entries(stats.value.vehiclesByArea).map(([name, value]) => ({
      name,
      value
    }))
    areaChart?.setOption({
      xAxis: { data: Object.keys(stats.value.vehiclesByArea) },
      series: [{ data: Object.values(stats.value.vehiclesByArea) }]
    })
  }

  if (stats.value.violationsByType) {
    const violationData = Object.entries(stats.value.violationsByType).map(([name, value]) => ({
      name,
      value
    }))
    violationChart?.setOption({
      series: [{ data: violationData }]
    })
  }
}

const initCharts = () => {
  const commonOptions = {
    tooltip: { trigger: 'item' },
    legend: { bottom: 10, left: 'center' }
  }

  statusChart = echarts.init(statusChartRef.value)
  statusChart.setOption({
    ...commonOptions,
    series: [{
      type: 'pie',
      radius: ['40%', '70%'],
      avoidLabelOverlap: false,
      itemStyle: { borderRadius: 10, borderColor: '#fff', borderWidth: 2 },
      label: { show: true, formatter: '{b}: {c} ({d}%)' },
      data: []
    }]
  })

  workOrderChart = echarts.init(workOrderChartRef.value)
  workOrderChart.setOption({
    ...commonOptions,
    series: [{
      type: 'pie',
      roseType: 'area',
      data: []
    }]
  })

  areaChart = echarts.init(areaChartRef.value)
  areaChart.setOption({
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: [] },
    yAxis: { type: 'value', name: '数量' },
    series: [{
      type: 'bar',
      data: [],
      itemStyle: { color: '#409EFF', borderRadius: [4, 4, 0, 0] }
    }],
    grid: { left: 50, right: 20, top: 20, bottom: 40 }
  })

  violationChart = echarts.init(violationChartRef.value)
  violationChart.setOption({
    ...commonOptions,
    series: [{
      type: 'pie',
      radius: [0, 90],
      data: []
    }]
  })

  window.addEventListener('resize', () => {
    statusChart?.resize()
    workOrderChart?.resize()
    areaChart?.resize()
    violationChart?.resize()
    map?.resize()
  })
}

onMounted(() => {
  initCharts()
  setTimeout(() => {
    initMap()
  }, 500)
  refreshData()

  refreshTimer = setInterval(() => {
    refreshData()
  }, 30000)
})

onUnmounted(() => {
  if (refreshTimer) clearInterval(refreshTimer)
  window.removeEventListener('resize', () => {})
  if (map) map.destroy()
})
</script>

<style scoped>
.dashboard {
  height: 100%;
}

.stat-card {
  cursor: pointer;
  transition: transform 0.3s, box-shadow 0.3s;
}

.stat-card:hover {
  transform: translateY(-5px);
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.15);
}

#dashboard-map {
  width: 100%;
  height: 400px;
  border-radius: 8px;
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

.vehicle-marker-dashboard {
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

.vehicle-marker-dashboard.low-battery {
  background: #f56c6c;
  box-shadow: 0 4px 12px rgba(245, 108, 108, 0.5);
}

.vehicle-marker-dashboard:hover {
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
