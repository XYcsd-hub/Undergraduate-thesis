<template>
  <div class="parking">
    <div class="page-header">
      <h2>停放管理</h2>
      <div class="action-buttons">
        <el-button v-if="isAdmin" :type="addMode ? 'success' : 'primary'" :disabled="mapState.phase !== 'ready'" @click="toggleAddMode">
          <el-icon><Plus /></el-icon> {{ addMode ? '退出添加' : '点击地图添加' }}
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <el-row :gutter="20" style="margin-bottom: 20px;">
      <el-col :span="6">
        <div class="stat-card">
          <div class="stat-value">{{ parkingLots.length }}</div>
          <div class="stat-label">停车点总数</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="stat-card">
          <div class="stat-value">{{ totalVehicles }}</div>
          <div class="stat-label">停车车辆总数</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="stat-card">
          <div class="stat-value">{{ availableSpaces }}</div>
          <div class="stat-label">可用车位</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="stat-card">
          <div class="stat-value">{{ occupancyRate }}%</div>
          <div class="stat-label">占用率</div>
        </div>
      </el-col>
    </el-row>

    <div class="table-container">
      <el-table :data="parkingLots" stripe style="width: 100%">
        <el-table-column prop="name" label="停车点名称" width="180" />
        <el-table-column prop="location" label="位置" width="150" />
        <el-table-column prop="totalSpaces" label="总车位" width="100" />
        <el-table-column prop="occupiedSpaces" label="已占用" width="100">
          <template #default="{ row }">
            <el-tag type="warning">{{ row.occupiedSpaces || 0 }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="availableSpaces" label="可用" width="100">
          <template #default="{ row }">
            <el-tag type="success">{{ (row.totalSpaces - (row.occupiedSpaces || 0)) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="占用率" width="120">
          <template #default="{ row }">
            <el-progress
              :percentage="row.totalSpaces > 0 ? Math.round(((row.occupiedSpaces || 0) / row.totalSpaces) * 100) : 0"
              :color="getProgressColor(((row.occupiedSpaces || 0) / row.totalSpaces) * 100)"
            />
          </template>
        </el-table-column>
        <el-table-column v-if="isAdmin" label="操作" fixed="right" width="180">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="showEditDialog(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-row :gutter="20" style="margin-top: 20px;">
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>学校地图 - 停车点分布</h3>
          </div>
          <MapStatus :state="mapState" data-map-panel="parking" @retry="startMap" />
          <div class="map-container">
            <div id="parking-map" ref="mapRef" class="parking-map"></div>
          </div>
        </div>
      </el-col>
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>停放区域统计</h3>
          </div>
          <div ref="statisticsChartRef" class="chart-container"></div>
        </div>
      </el-col>
    </el-row>

    <el-dialog v-if="isAdmin" v-model="dialogVisible" :title="dialogTitle" width="600px" class="form-dialog" :modal="false" append-to-body>
      <el-form :model="parkingForm" label-width="100px">
        <el-form-item label="名称">
          <el-input v-model="parkingForm.name" placeholder="如：教学楼A栋停车点" />
        </el-form-item>
        <el-form-item label="位置">
          <el-input v-model="parkingForm.location" placeholder="如：教学楼A栋门口" />
        </el-form-item>
        <el-form-item label="总车位">
          <el-input-number v-model="parkingForm.totalSpaces" :min="1" :max="100" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="parkingForm.description" type="textarea" placeholder="停车点描述信息" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onUnmounted, nextTick } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { parkingLotsApi } from '@/features/fleet/api'
import { currentUser } from '@/features/accounts/session'
import { createLifetime, createMarker, getPosition, loadAMap, markerContent, removeMarkers, subscribeAMapErrors, watchMapInitialization } from '@/shared/maps'
import { CAMPUS_CENTER, CAMPUS_PATH } from '@/features/fleet/mapConfig'
import MapStatus from '@/shared/maps/MapStatus.vue'
import { createMapController, safelyDestroyMap, safelyRemoveMarkers } from '@/shared/maps/controller'
import { parkingPayload } from '@/features/fleet/forms'
import { resetForm } from '@/shared/forms/fields'

const parkingLots = ref([])
const isAdmin = computed(() => currentUser.value?.role === 'admin')
const mapState = ref({ phase: 'loading', kind: 'loading', message: '' })
const lifetime = createLifetime()
const mapController = createMapController({ state: mapState, lifetime, makeLifetime: createLifetime, load: loadAMap,
  subscribe: subscribeAMapErrors, watch: watchMapInitialization, cleanup: () => resetMap() })
let refreshing = false
const dialogVisible = ref(false)
const dialogTitle = ref('添加停车点')
const isEdit = ref(false)
const saving = ref(false)
const addMode = ref(false)
const addMarkerPos = ref(null)
const statisticsChartRef = ref(null)
const mapRef = ref(null)
let statisticsChart = null
let map = null
let campusBoundary = null
let parkingMarkers = []
let buildingMarkers = []

const campusPath = CAMPUS_PATH

const campusBuildings = [
  { name: '学生公寓1号楼', lat: 30.2195, lng: 103.8680 },
  { name: '学生公寓2号楼', lat: 30.2190, lng: 103.8695 },
  { name: '学生公寓3号楼', lat: 30.2185, lng: 103.8710 },
  { name: '教学楼A栋', lat: 30.2175, lng: 103.8720 },
  { name: '教学楼B栋', lat: 30.2170, lng: 103.8740 },
  { name: '图书馆', lat: 30.2160, lng: 103.8750 },
  { name: '实验楼', lat: 30.2140, lng: 103.8755 },
  { name: '食堂', lat: 30.2165, lng: 103.8690 },
  { name: '体育馆', lat: 30.2135, lng: 103.8730 },
  { name: '行政楼', lat: 30.2150, lng: 103.8720 },
  { name: '综合楼', lat: 30.2175, lng: 103.8745 },
  { name: '研究院', lat: 30.2130, lng: 103.8750 },
  { name: '实训楼', lat: 30.2145, lng: 103.8705 },
  { name: '学生公寓1号楼', lat: 30.2155, lng: 103.8740 },
  { name: '后勤楼', lat: 30.2135, lng: 103.8700 },
  { name: '校医院', lat: 30.2180, lng: 103.8750 }
]

const parkingDefaults = {
  id: null,
  name: '',
  location: '',
  latitude: null,
  longitude: null,
  totalSpaces: 20,
  occupiedSpaces: 0,
  description: ''
}
const parkingForm = reactive({ ...parkingDefaults })

const totalVehicles = computed(() => {
  return parkingLots.value.reduce((sum, p) => sum + (p.occupiedSpaces || 0), 0)
})

const availableSpaces = computed(() => {
  return parkingLots.value.reduce((sum, p) => sum + (p.totalSpaces - (p.occupiedSpaces || 0)), 0)
})

const occupancyRate = computed(() => {
  const total = parkingLots.value.reduce((sum, p) => sum + p.totalSpaces, 0)
  if (total === 0) return 0
  return Math.round((totalVehicles.value / total) * 100)
})

const getProgressColor = (percentage) => {
  if (percentage >= 90) return '#f56c6c'
  if (percentage >= 70) return '#e6a23c'
  return '#67c23a'
}

const getNearestBuilding = (lat, lng) => {
  let nearestBuilding = null
  let minDistance = Infinity
  
  for (const building of campusBuildings) {
    const dLat = building.lat - lat
    const dLng = building.lng - lng
    const distance = Math.sqrt(dLat * dLat + dLng * dLng) * 111000
    
    if (distance < minDistance) {
      minDistance = distance
      nearestBuilding = building
    }
  }
  
  return nearestBuilding
}

const toggleAddMode = () => {
  if (!isAdmin.value) return
  addMode.value = !addMode.value
  if (addMode.value) {
    ElMessage.info('点击地图上的位置来添加停车点')
  }
}

const showEditDialog = (row) => {
  if (!isAdmin.value) return
  isEdit.value = true
  dialogTitle.value = '编辑停车点'
  resetForm(parkingForm, parkingDefaults, row)
  dialogVisible.value = true
}

const handleSave = async () => {
  if (!isAdmin.value) return
  if (!parkingForm.name) {
    ElMessage.warning('请输入停车点名称')
    return
  }
  if (saving.value) return
  saving.value = true
  try {
    const formData = parkingPayload(parkingForm)
    if (isEdit.value) {
      await parkingLotsApi.update(parkingForm.id, formData)
      if (lifetime.active) ElMessage.success('更新成功')
    } else {
      await parkingLotsApi.create(formData)
      if (lifetime.active) ElMessage.success('添加成功')
    }
    if (!lifetime.active) return
    dialogVisible.value = false
    refreshData()
  } catch (error) {
    if (lifetime.active) ElMessage.error(error.response?.data?.message || error.message || '操作失败')
  } finally {
    saving.value = false
  }
}

const handleDelete = async (row) => {
  if (!isAdmin.value) return
  try {
    await ElMessageBox.confirm(`确定删除停车点 ${row.name}?`, '提示', { type: 'warning' })
    if (!lifetime.active || !isAdmin.value) return
    await parkingLotsApi.delete(row.id)
    if (!lifetime.active) return
    ElMessage.success('删除成功')
    refreshData()
  } catch (error) {
    if (lifetime.active && error !== 'cancel' && error !== 'close') ElMessage.error(error.response?.data?.message || error.message || '删除失败')
  }
}

const refreshData = async () => {
  if (!lifetime.active || refreshing) return
  refreshing = true
  try {
    const res = await parkingLotsApi.getAll()
    if (!lifetime.active) return
    if (res.success) {
      parkingLots.value = res.data || []
    }
    updateChart()
    updateParkingMarkers()
  } catch (error) {
    if (lifetime.active) ElMessage.error(error.response?.data?.message || error.message || '停车点数据加载失败')
  } finally {
    refreshing = false
  }
}

const initMap = () => {
  map = new AMap.Map('parking-map', {
    zoom: 19,
    center: [CAMPUS_CENTER.lng, CAMPUS_CENTER.lat],
    viewMode: '2D',
    mapStyle: 'amap://styles/light',
    features: ['bg', 'road', 'building', 'point']
  })

  mapController.track(map, () => {
    renderCampusBoundary()
    renderParkingMarkers()
    renderBuildingMarkers()
  })

  mapController.listen(map, 'click', handleMapClick)
}

const resetMap = () => {
  safelyRemoveMarkers(parkingMarkers, removeMarkers)
  safelyRemoveMarkers(buildingMarkers, removeMarkers)
  parkingMarkers = []
  buildingMarkers = []
  safelyDestroyMap(map)
  map = null
  campusBoundary = null
  addMode.value = false
  mapRef.value?.replaceChildren()
}

const startMap = () => mapController.start(initMap)

const handleMapClick = (event) => {
  if (!isAdmin.value || !addMode.value) return
  const position = getPosition({ latitude: event.lnglat.lat, longitude: event.lnglat.lng })
  if (!position) return
  if (!AMap.GeometryUtil.isPointInPolygon(new AMap.LngLat(position.lng, position.lat), campusPath)) {
    ElMessage.warning('只能在校园区域内添加停车点')
    return
  }
  addMarkerPos.value = { lat: Number(position.lat.toFixed(6)), lng: Number(position.lng.toFixed(6)) }
  isEdit.value = false
  dialogTitle.value = '添加停车点'
  resetForm(parkingForm, parkingDefaults, {
    latitude: addMarkerPos.value.lat, longitude: addMarkerPos.value.lng,
    location: getNearestBuilding(position.lat, position.lng)?.name || '校园内'
  })
  dialogVisible.value = true
  addMode.value = false
}

const renderCampusBoundary = () => {
  if (!map) return
  if (campusBoundary) campusBoundary.setMap(null)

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

  mapController.listen(campusBoundary, 'click', handleMapClick)

  campusBoundary.setMap(map)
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
      content: markerContent(`parking-marker ${isFull ? 'full' : isLow ? 'low' : ''}`, [{ className: 'parking-name', text: String(p.name ?? '').substring(0, 4) }, { className: 'parking-count', text: `${available}/${p.totalSpaces}` }]),
      offset: new AMap.Pixel(-35, -35),
      extData: p
    }, () => mapController.render(() => {
      if (isAdmin.value) showEditDialog(p)
      else ElMessage.info(`${p.name}：可用车位 ${available}/${p.totalSpaces}`)
    }))

    parkingMarkers.push(marker)
    marker.setMap(map)
  })
}

const renderBuildingMarkers = () => {
  if (!map) return
  
  removeMarkers(buildingMarkers)
  buildingMarkers = []
  
  campusBuildings.forEach(building => {
    const marker = createMarker(AMap, {
      position: [building.lng, building.lat],
      content: markerContent('building-marker', [{ className: 'building-icon', text: '🏢' }]),
      offset: new AMap.Pixel(-15, -15),
      extData: building,
      zIndex: 50
    }, () => mapController.render(() => {
      ElMessage.info(`点击位置：${building.name}`)
    }))
    
    buildingMarkers.push(marker)
    marker.setMap(map)
  })
}

const updateParkingMarkers = () => {
  if (map) mapController.render(renderParkingMarkers)
}

const updateChart = () => {
  if (!statisticsChart) return

  const data = parkingLots.value.map(p => ({
    name: p.name,
    value: p.occupiedSpaces || 0
  }))

  statisticsChart.setOption({
    tooltip: { trigger: 'item', renderMode: 'richText' },
    legend: { bottom: 10, left: 'center' },
    series: [{
      type: 'pie',
      radius: ['40%', '70%'],
      data: data.length > 0 ? data : [{ name: '暂无数据', value: 0 }]
    }]
  })
}

const initChart = async () => {
  const echarts = await import('@/shared/charts')
  if (!lifetime.active || !statisticsChartRef.value) return
  statisticsChart = echarts.init(statisticsChartRef.value)
  statisticsChart.setOption({
    tooltip: { trigger: 'item', renderMode: 'richText' },
    legend: { bottom: 10, left: 'center' },
    series: [{
      type: 'pie',
      radius: ['40%', '70%'],
      data: []
    }]
  })

  lifetime.listen(window, 'resize', () => { statisticsChart?.resize(); mapController.render(() => map?.resize()) })
  updateChart()
}

onMounted(async () => {
  await nextTick()
  if (!lifetime.active) return
  initChart().catch(() => { if (lifetime.active) ElMessage.error('图表加载失败，请重试') })
  startMap()
  refreshData()
})

onUnmounted(() => {
  lifetime.dispose()
  statisticsChart?.dispose()
})
</script>

<style>
.map-container {
  border-radius: 8px;
  overflow: hidden;
}

.parking-map {
  width: 100%;
  height: 400px;
}

.parking-marker {
  width: 70px;
  height: 70px;
  background: linear-gradient(135deg, #409EFF 0%, #337ecc 100%);
  border-radius: 50%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #fff;
  box-shadow: 0 4px 12px rgba(64, 158, 255, 0.5);
  cursor: pointer;
  transition: transform 0.2s;
  border: 3px solid #fff;
}

.parking-marker:hover {
  transform: scale(1.1);
}

.parking-marker.full {
  background: linear-gradient(135deg, #f56c6c 0%, #c55b5b 100%);
  box-shadow: 0 4px 12px rgba(245, 108, 108, 0.5);
}

.parking-marker.low {
  background: linear-gradient(135deg, #e6a23c 0%, #c98a35 100%);
  box-shadow: 0 4px 12px rgba(230, 162, 60, 0.5);
}

.parking-name {
  font-size: 11px;
  font-weight: bold;
  text-align: center;
  line-height: 1.2;
  max-width: 60px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.parking-count {
  font-size: 12px;
  font-weight: 600;
}

.building-marker {
  width: 30px;
  height: 30px;
  background: rgba(255, 255, 255, 0.9);
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.15);
  cursor: pointer;
  border: 2px solid #67c23a;
  transition: all 0.2s;
}

.building-marker:hover {
  transform: scale(1.2);
  box-shadow: 0 4px 12px rgba(103, 194, 58, 0.4);
}

.building-icon {
  font-size: 14px;
}
</style>
