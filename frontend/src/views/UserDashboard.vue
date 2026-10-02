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
        <div class="stat-value">{{ availableVehicles }}</div>
        <div class="stat-label">可用车辆</div>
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
            <h3>可用车辆列表</h3>
          </div>
          <el-table :data="availableVehicleList" style="width: 100%">
            <el-table-column prop="vehicleNumber" label="车牌号" width="120" />
            <el-table-column prop="batteryLevel" label="电量" width="100">
              <template #default="{ row }">
                <el-tag :type="getBatteryType(row.batteryLevel)">{{ row.batteryLevel }}%</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="parkingLotName" label="停车点" />
          </el-table>
        </div>
      </el-col>
      <el-col :span="12">
        <div class="table-container">
          <div class="card-header">
            <h3>停车点分布</h3>
          </div>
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
import api from '@/api'

const mapRef = ref(null)
const vehicleMapRef = ref(null)
let map = null
let vehicleMap = null

const vehicles = ref([])
const parkingLots = ref([])
const stations = ref([])

const availableVehicles = computed(() => {
  return vehicles.value.filter(v => v.status === 'IDLE' || v.status === 'AVAILABLE').length
})

const lowBatteryCount = computed(() => {
  return vehicles.value.filter(v => v.batteryLevel < 20).length
})

const availableVehicleList = computed(() => {
  return vehicles.value
    .filter(v => v.status === 'IDLE' || v.status === 'AVAILABLE')
    .map(v => ({
      ...v,
      parkingLotName: parkingLots.value.find(p => p.id === v.parkingLotId)?.name || '未知'
    }))
})

const getBatteryType = (level) => {
  if (level < 20) return 'danger'
  if (level < 50) return 'warning'
  return 'success'
}

const loadData = async () => {
  try {
    const [vData, pData, sData] = await Promise.all([
      api.getVehicles(),
      api.getParkingLots(),
      api.getStations()
    ])
    vehicles.value = vData
    parkingLots.value = pData
    stations.value = sData
  } catch (error) {
    console.error('加载数据失败:', error)
  }
}

const initMap = () => {
  if (!mapRef.value) return

  map = new AMap.Map('user-map', {
    zoom: 16,
    center: [103.8714, 30.2156],
    mapStyle: 'amap://styles/satellite',
    viewMode: '3D'
  })

  setTimeout(() => {
    if (map) {
      parkingLots.value.forEach(lot => {
        if (lot.latitude && lot.longitude) {
          const marker = new AMap.Marker({
            position: [lot.longitude, lot.latitude],
            title: lot.name,
            content: '<div class="parking-lot-marker">' + lot.name.charAt(0) + '</div>',
            offset: new AMap.Pixel(-20, -20)
          })
          map.add(marker)
        }
      })

      stations.value.forEach(station => {
        if (station.latitude && station.longitude) {
          const marker = new AMap.Marker({
            position: [station.longitude, station.latitude],
            title: station.stationName,
            content: '<div class="station-marker-amap">' + station.stationName.charAt(0) + '</div>',
            offset: new AMap.Pixel(-20, -20)
          })
          map.add(marker)
        }
      })
    }
  }, 500)
}

const initVehicleMap = () => {
  if (!vehicleMapRef.value) return

  vehicleMap = new AMap.Map('vehicle-map', {
    zoom: 16,
    center: [103.8714, 30.2156],
    mapStyle: 'amap://styles/satellite',
    viewMode: '3D'
  })

  const CAMPUS_BOUNDARY = [
    [103.8670, 30.2200],
    [103.8760, 30.2190],
    [103.8750, 30.2110],
    [103.8665, 30.2120]
  ]

  setTimeout(() => {
    if (vehicleMap) {
      const polygon = new AMap.Polygon({
        path: CAMPUS_BOUNDARY,
        strokeColor: '#67c23a',
        strokeWeight: 3,
        fillOpacity: 0.1,
        fillColor: '#67c23a'
      })
      vehicleMap.add(polygon)

      vehicles.value.forEach(vehicle => {
        const position = getVehiclePosition(vehicle)
        if (position) {
          const marker = new AMap.Marker({
            position: [position.lng, position.lat],
            title: `车辆: ${vehicle.vehicleNumber}\n电量: ${vehicle.batteryLevel}%`,
            content: `<div class="vehicle-marker-amap ${vehicle.batteryLevel < 20 ? 'low-battery' : ''}">${vehicle.batteryLevel}</div>`,
            offset: new AMap.Pixel(-20, -20)
          })
          vehicleMap.add(marker)
        }
      })
    }
  }, 500)
}

const getVehiclePosition = (vehicle) => {
  if (vehicle.parkingLotId) {
    const lot = parkingLots.value.find(p => p.id === vehicle.parkingLotId)
    if (lot && lot.latitude && lot.longitude) {
      return { lng: lot.longitude, lat: lot.latitude }
    }
  }
  return { lng: 103.8714 + (Math.random() - 0.5) * 0.005, lat: 30.2156 + (Math.random() - 0.5) * 0.005 }
}

const refreshData = async () => {
  await loadData()
  ElMessage.success('数据已刷新')
}

onMounted(async () => {
  await loadData()
  initMap()
  initVehicleMap()
})

onUnmounted(() => {
  if (map) {
    map.destroy()
  }
  if (vehicleMap) {
    vehicleMap.destroy()
  }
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
