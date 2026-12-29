<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as AmapLoaderModule from '@amap/amap-jsapi-loader'

import type { AreaVO, VehicleLiveVO } from '@/types'
import { buildCampusMaskPath, isInCampusBounds, resolveCampusMapConfig } from '@/utils/campusMap'

const props = defineProps<{
  vehicles: VehicleLiveVO[]
  areas: AreaVO[]
}>()

interface AmapMap {
  destroy: () => void
  clearMap: () => void
  setLimitBounds: (bounds: unknown) => void
}

interface AmapNamespace {
  Map: new (container: HTMLElement, options: Record<string, unknown>) => AmapMap
  Polygon: new (options: Record<string, unknown>) => unknown
  Marker: new (options: Record<string, unknown>) => unknown
  Bounds: new (southWest: unknown, northEast: unknown) => unknown
  LngLat: new (lng: number, lat: number) => unknown
}

interface AmapLoaderLike {
  load: (options: { key: string; version: string; plugins?: string[] }) => Promise<unknown>
}

const amapKey = import.meta.env.VITE_AMAP_JS_KEY || ''
const securityCode = import.meta.env.VITE_AMAP_SECURITY_CODE || ''
const campusConfig = resolveCampusMapConfig(
  import.meta.env as unknown as Record<string, string | undefined>,
)

const containerRef = ref<HTMLElement | null>(null)
const mapReady = ref(false)
const mapError = ref('')
let mapInstance: AmapMap | null = null
let amapNamespace: AmapNamespace | null = null
let initializing = false

const showMap = computed(() => Boolean(amapKey && !mapError.value))

async function initMap() {
  if (mapReady.value || initializing || !showMap.value || !containerRef.value) {
    return
  }
  initializing = true
  try {
    if (securityCode) {
      window._AMapSecurityConfig = { securityJsCode: securityCode }
    }
    const loaderModule = AmapLoaderModule as unknown as {
      load?: AmapLoaderLike['load']
      default?: AmapLoaderLike
    }
    const loader: AmapLoaderLike | undefined = loaderModule.load
      ? { load: loaderModule.load }
      : loaderModule.default
    if (!loader) {
      throw new Error('高德地图加载器不可用')
    }
    const AMap = (await loader.load({
      key: amapKey,
      version: '2.0',
      plugins: [],
    })) as AmapNamespace
    if (!containerRef.value) {
      return
    }
    amapNamespace = AMap
    const campusBounds = new AMap.Bounds(
      new AMap.LngLat(campusConfig.bounds.southWest[0], campusConfig.bounds.southWest[1]),
      new AMap.LngLat(campusConfig.bounds.northEast[0], campusConfig.bounds.northEast[1]),
    )
    mapInstance = new AMap.Map(containerRef.value, {
      zoom: campusConfig.zoom,
      zooms: [campusConfig.minZoom, campusConfig.maxZoom],
      center: campusConfig.center,
      viewMode: '2D',
      limitBounds: campusBounds,
    })
    mapInstance.setLimitBounds(campusBounds)
    mapReady.value = true
    renderOverlays()
  } catch (error) {
    mapError.value = error instanceof Error ? error.message : '高德地图加载失败'
  } finally {
    initializing = false
  }
}

function renderOverlays() {
  if (!mapInstance || !amapNamespace) {
    return
  }
  mapInstance.clearMap()
  // Opaque mask outside the campus bounds: hides streets/places outside the school.
  const maskPath = buildCampusMaskPath(campusConfig.bounds)
  new amapNamespace.Polygon({
    map: mapInstance,
    path: maskPath,
    strokeWeight: 0,
    strokeOpacity: 0,
    fillColor: '#f5f7fa',
    fillOpacity: 1,
    zIndex: 1,
    bubble: true,
  })
  // Visible dashed campus boundary ring.
  new amapNamespace.Polygon({
    map: mapInstance,
    path: maskPath[1] ?? [],
    strokeColor: '#409eff',
    strokeWeight: 2,
    strokeStyle: 'dashed',
    fillOpacity: 0,
    zIndex: 20,
    bubble: true,
  })
  for (const area of props.areas) {
    const areaInsideCampus =
      area.boundary.length >= 3 &&
      area.boundary.every((point) => isInCampusBounds(point.lng, point.lat, campusConfig.bounds))
    if (areaInsideCampus) {
      new amapNamespace.Polygon({
        map: mapInstance,
        path: area.boundary.map((point) => [point.lng, point.lat]),
        strokeColor: area.areaType === 'NO_PARKING' ? '#f56c6c' : '#409eff',
        strokeWeight: 2,
        fillColor: area.areaType === 'NO_PARKING' ? '#f56c6c' : '#409eff',
        fillOpacity: 0.15,
        title: `${area.name}（${area.areaType}）`,
      })
    }
  }
  for (const vehicle of props.vehicles) {
    if (
      vehicle.longitude != null &&
      vehicle.latitude != null &&
      isInCampusBounds(vehicle.longitude, vehicle.latitude, campusConfig.bounds)
    ) {
      new amapNamespace.Marker({
        map: mapInstance,
        position: [vehicle.longitude, vehicle.latitude],
        title: `${vehicle.vehicleNo} · ${vehicle.status} · 电量 ${vehicle.batteryLevel ?? '-'}`,
      })
    }
  }
}

onMounted(() => {
  if (showMap.value) {
    void initMap()
  }
})

watch(
  () => props.areas,
  async () => {
    if (!mapReady.value) {
      await initMap()
    } else {
      renderOverlays()
    }
  },
  { deep: true },
)

watch(
  () => props.vehicles,
  () => {
    if (mapReady.value) {
      renderOverlays()
    }
  },
  { deep: true },
)

onBeforeUnmount(() => {
  mapInstance?.destroy()
  mapInstance = null
  amapNamespace = null
  mapReady.value = false
})
</script>

<template>
  <div class="campus-map">
    <el-alert
      v-if="!amapKey"
      type="info"
      :closable="false"
      show-icon
      title="高德地图未配置"
      description="请配置 VITE_AMAP_JS_KEY 与 VITE_AMAP_SECURITY_CODE 后刷新页面。"
    />
    <el-alert
      v-else-if="mapError"
      type="error"
      :closable="false"
      show-icon
      title="高德地图加载失败"
      :description="mapError"
    />
    <div v-show="showMap" ref="containerRef" class="campus-map__canvas"></div>
    <p class="campus-map__legend">
      地图仅显示四川大学锦江学院校园范围内区域（GCJ-02），校外街道与地点已隐藏、不可拖动到校外；虚线为校园显示边界，多边形为校内站点与围栏（蓝色为可用区域，红色为禁停区域），标记为车辆实时位置。
    </p>
  </div>
</template>

<style scoped>
.campus-map {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.campus-map__canvas {
  width: 100%;
  height: 420px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid #e4e7ed;
}

.campus-map__legend {
  margin: 0;
  font-size: 12px;
  color: #909399;
}
</style>
