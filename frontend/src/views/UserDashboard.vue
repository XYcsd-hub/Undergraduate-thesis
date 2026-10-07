<template>
  <div class="user-dashboard">
    <div class="page-header">
      <h2>用户端</h2>
      <el-button type="primary" @click="refreshData">
        <el-icon><Refresh /></el-icon> 刷新数据
      </el-button>
    </div>

    <div class="grid-container">
      <div class="stat-card">
        <div class="stat-value">{{ inUseVehicles }}</div>
        <div class="stat-label">在用车辆</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ parkingLots.length }}</div>
        <div class="stat-label">停车点数量</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ stations.length }}</div>
        <div class="stat-label">换电站数量</div>
      </div>
      <div class="stat-card">
        <div class="stat-value">{{ lowBatteryCount }}</div>
        <div class="stat-label">低电量车辆</div>
      </div>
    </div>

    <el-row :gutter="20">
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>在用车辆列表</h3>
          </div>
          <el-table :data="inUseVehicleList" style="width: 100%">
            <el-table-column prop="vehicleNumber" label="车牌号" width="120" />
            <el-table-column prop="batteryLevel" label="电量" width="100">
              <template #default="{ row }">
                <el-tag :type="getBatteryType(row.batteryLevel)">{{ row.batteryLevel }}%</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="parkingLotName" label="停车点" />
            <el-table-column label="定位">
              <template #default="{ row }">{{ getVehiclePosition(row) ? `${row.latitude}, ${row.longitude}` : '暂无定位' }}</template>
            </el-table-column>
          </el-table>
        </div>
      </el-col>
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>停车点分布</h3>
          </div>
          <MapStatus :state="mapState" data-map-panel="user-parking" @retry="startMaps" />
          <div id="user-map" ref="mapRef"></div>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="20" style="margin-top: 20px;">
      <el-col :span="24">
        <div class="table-container">
          <div class="card-header">
            <h3>校园车辆位置</h3>
          </div>
          <el-alert v-if="missingLocationCount" :title="`${missingLocationCount} 辆车辆暂无有效定位，未显示地图标记`" type="info" :closable="false" />
          <MapStatus :state="mapState" data-map-panel="user-vehicles" @retry="startMaps" />
          <div id="vehicle-map" ref="vehicleMapRef"></div>
        </div>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { vehiclesApi, parkingLotsApi } from '@/features/fleet/api'
import { stationsApi } from '@/features/energy/api'
import { createLifetime, createMarker, getPosition, loadAMap, markerContent, removeMarkers, subscribeAMapErrors, watchMapInitialization } from '@/shared/maps'
import { CAMPUS_CENTER, CAMPUS_PATH } from '@/features/fleet/mapConfig'
import MapStatus from '@/shared/maps/MapStatus.vue'
import { createMapController, safelyDestroyMap, safelyRemoveMarkers } from '@/shared/maps/controller'

const mapRef = ref(null)
const vehicleMapRef = ref(null)
const mapState = ref({ phase: 'loading', kind: 'loading', message: '' })
let map = null
let vehicleMap = null
let mapMarkers = []
let vehicleMarkers = []
const lifetime = createLifetime()
const mapController = createMapController({ state: mapState, lifetime, makeLifetime: createLifetime, load: loadAMap,
  subscribe: subscribeAMapErrors, watch: watchMapInitialization, cleanup: () => resetMaps() })
let refreshing = false

const vehicles = ref([])
const parkingLots = ref([])
const stations = ref([])

const inUseVehicles = computed(() => vehicles.value.filter(v => v.status === 'IN_USE').length)
const missingLocationCount = computed(() => vehicles.value.filter(v => !getPosition(v)).length)

const lowBatteryCount = computed(() => {
  return vehicles.value.filter(v => v.batteryLevel < 20).length
})

const inUseVehicleList = computed(() => {
  return vehicles.value
    .filter(v => v.status === 'IN_USE')
    .map(v => ({
      ...v,
      parkingLotName: parkingLots.value.find(p => String(p.id) === String(v.parkingLotId))?.name || '未知'
    }))
})

const getBatteryType = (level) => {
  if (level < 20) return 'danger'
  if (level < 50) return 'warning'
  return 'success'
}

const loadData = async () => {
  if (!lifetime.active || refreshing) return
  refreshing = true
  try {
    const [vehicleResponse, parkingResponse, stationResponse] = await Promise.all([
      vehiclesApi.getByStatus('IN_USE'),
      parkingLotsApi.getAll(),
      stationsApi.getAll()
    ])
    if (!lifetime.active) return
    vehicles.value = vehicleResponse.data || []
    parkingLots.value = parkingResponse.data || []
    stations.value = stationResponse.data || []
    mapController.render(renderMarkers)
  } catch (error) {
    if (lifetime.active) ElMessage.error(error.response?.data?.message || error.message || '首页数据加载失败')
  } finally {
    refreshing = false
  }
}

const initMap = () => {
  map = new AMap.Map('user-map', {
    zoom: 16,
    center: [CAMPUS_CENTER.lng, CAMPUS_CENTER.lat],
    mapStyle: 'amap://styles/satellite',
    viewMode: '3D'
  })

  mapController.track(map, renderParkingMarkers)
}

const initVehicleMap = () => {
  vehicleMap = new AMap.Map('vehicle-map', {
    zoom: 16,
    center: [CAMPUS_CENTER.lng, CAMPUS_CENTER.lat],
    mapStyle: 'amap://styles/satellite',
    viewMode: '3D'
  })

  mapController.track(vehicleMap, () => {
    const polygon = new AMap.Polygon({ path: CAMPUS_PATH, strokeColor: '#67c23a', strokeWeight: 3, fillOpacity: 0.1, fillColor: '#67c23a' })
    vehicleMap.add(polygon)
    renderVehicleMarkers()
  })
}

const resetMaps = () => {
  safelyRemoveMarkers(mapMarkers, removeMarkers)
  safelyRemoveMarkers(vehicleMarkers, removeMarkers)
  mapMarkers = []
  vehicleMarkers = []
  safelyDestroyMap(map)
  safelyDestroyMap(vehicleMap)
  map = null
  vehicleMap = null
  mapRef.value?.replaceChildren()
  vehicleMapRef.value?.replaceChildren()
}

const startMaps = () => mapController.start(() => { initMap(); initVehicleMap() })

const getVehiclePosition = getPosition

const renderParkingMarkers = () => {
  removeMarkers(mapMarkers)
  mapMarkers = []
  if (map && typeof AMap !== 'undefined') {
    for (const item of [...parkingLots.value.map(x => ({ ...x, title: x.name, kind: 'parking-lot-marker' })), ...stations.value.map(x => ({ ...x, title: x.stationName, kind: 'station-marker-amap' }))]) {
      const position = getPosition(item)
      if (!position) continue
      const marker = createMarker(AMap, { position: [position.lng, position.lat], title: item.title, content: markerContent(item.kind, [{ text: String(item.title || '?').charAt(0) }]), offset: new AMap.Pixel(-20, -20) })
      mapMarkers.push(marker); map.add(marker)
    }
  }
}

const renderVehicleMarkers = () => {
  removeMarkers(vehicleMarkers)
  vehicleMarkers = []
  if (vehicleMap && typeof AMap !== 'undefined') {
    for (const vehicle of vehicles.value) {
      const position = getVehiclePosition(vehicle)
      if (!position) continue
      const marker = createMarker(AMap, { position: [position.lng, position.lat], title: `车辆: ${vehicle.vehicleNumber}\n电量: ${vehicle.batteryLevel}%`, content: markerContent(`vehicle-marker-amap ${vehicle.batteryLevel < 20 ? 'low-battery' : ''}`, [{ text: vehicle.batteryLevel ?? '-' }]), offset: new AMap.Pixel(-20, -20) })
      vehicleMarkers.push(marker); vehicleMap.add(marker)
    }
  }
}

const renderMarkers = () => { renderParkingMarkers(); renderVehicleMarkers() }

const refreshData = async () => {
  await loadData()
}

onMounted(async () => {
  startMaps()
  lifetime.listen(window, 'resize', () => mapController.render(() => { map?.resize(); vehicleMap?.resize() }))
  await loadData()
})

onUnmounted(() => {
  lifetime.dispose()
})
</script>

<style scoped>
.user-dashboard {
  padding: 20px;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.page-header h2 {
  margin: 0;
  color: #333;
}

.grid-container {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 20px;
  margin-bottom: 20px;
}

.stat-card {
  background: #fff;
  padding: 20px;
  border-radius: 8px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.1);
  text-align: center;
}

.stat-value {
  font-size: 32px;
  font-weight: bold;
  color: #409EFF;
}

.stat-label {
  font-size: 14px;
  color: #666;
  margin-top: 10px;
}

.table-container {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.1);
}

.card-header {
  margin-bottom: 15px;
}

.card-header h3 {
  margin: 0;
  color: #333;
  font-size: 16px;
}

#user-map,
#vehicle-map {
  width: 100%;
  height: 350px;
  border-radius: 8px;
}

.parking-lot-marker {
  width: 40px;
  height: 40px;
  background: #67c23a;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 14px;
  font-weight: bold;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(103, 194, 58, 0.5);
  border: 2px solid #fff;
}

.station-marker-amap {
  width: 40px;
  height: 40px;
  background: #e6a23c;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 14px;
  font-weight: bold;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(230, 162, 60, 0.5);
  border: 2px solid #fff;
}

.vehicle-marker-amap {
  width: 40px;
  height: 40px;
  background: #409EFF;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 12px;
  font-weight: bold;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(64, 158, 255, 0.5);
  border: 2px solid #fff;
}

.vehicle-marker-amap.low-battery {
  background: #f56c6c;
  box-shadow: 0 2px 8px rgba(245, 108, 108, 0.5);
}
</style>
