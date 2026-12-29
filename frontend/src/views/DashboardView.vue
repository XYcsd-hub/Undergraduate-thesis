<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'

import { apiGet, getErrorMessage } from '@/api/http'
import type { DashboardOverviewVO } from '@/types'

const loading = ref(false)
const overview = ref<DashboardOverviewVO | null>(null)

function dateString(date: Date): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

const today = new Date()
const weekAgo = new Date(today.getTime() - 6 * 24 * 60 * 60 * 1000)
const startDate = ref(dateString(weekAgo))
const endDate = ref(dateString(today))

const workOrderChartRef = ref<HTMLElement | null>(null)
const stationChartRef = ref<HTMLElement | null>(null)
const dispatchChartRef = ref<HTMLElement | null>(null)
const trendChartRef = ref<HTMLElement | null>(null)

let workOrderChart: ReturnType<typeof echarts.init> | null = null
let stationChart: ReturnType<typeof echarts.init> | null = null
let dispatchChart: ReturnType<typeof echarts.init> | null = null
let trendChart: ReturnType<typeof echarts.init> | null = null

function renderCharts() {
  const data = overview.value
  if (!data) return
  if (workOrderChartRef.value) {
    workOrderChart = workOrderChart || echarts.init(workOrderChartRef.value)
    workOrderChart.setOption({
      title: { text: '维修工单状态', left: 'center', textStyle: { fontSize: 14 } },
      tooltip: { trigger: 'item' },
      series: [
        {
          type: 'pie',
          radius: ['40%', '70%'],
          data: [
            { name: '待处理', value: data.workOrderStats.pending },
            { name: '维修中', value: data.workOrderStats.repairing },
            { name: '已完成', value: data.workOrderStats.completed },
          ],
        },
      ],
    })
  }
  if (stationChartRef.value) {
    stationChart = stationChart || echarts.init(stationChartRef.value)
    stationChart.setOption({
      title: { text: '站点车辆分布', left: 'center', textStyle: { fontSize: 14 } },
      tooltip: { trigger: 'axis' },
      legend: { bottom: 0 },
      grid: { left: 40, right: 20, top: 50, bottom: 50 },
      xAxis: { type: 'category', data: data.stationSupplyDemand.map((item) => item.areaName) },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          name: '可用',
          type: 'bar',
          stack: 'vehicles',
          data: data.stationSupplyDemand.map((item) => item.available),
        },
        {
          name: '已预约',
          type: 'bar',
          stack: 'vehicles',
          data: data.stationSupplyDemand.map((item) => item.reserved),
        },
        {
          name: '使用中',
          type: 'bar',
          stack: 'vehicles',
          data: data.stationSupplyDemand.map((item) => item.inUse),
        },
        {
          name: '故障',
          type: 'bar',
          stack: 'vehicles',
          data: data.stationSupplyDemand.map((item) => item.fault),
        },
      ],
    })
  }
  if (dispatchChartRef.value) {
    dispatchChart = dispatchChart || echarts.init(dispatchChartRef.value)
    dispatchChart.setOption({
      title: { text: '调度方案与任务统计', left: 'center', textStyle: { fontSize: 14 } },
      tooltip: { trigger: 'axis' },
      grid: { left: 40, right: 20, top: 50, bottom: 30 },
      xAxis: { type: 'category', data: ['方案总数', '已确认', '已驳回', '任务总数', '任务完成'] },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          type: 'bar',
          data: [
            data.dispatchStats.planCount,
            data.dispatchStats.confirmedCount,
            data.dispatchStats.rejectedCount,
            data.dispatchStats.taskCount,
            data.dispatchStats.taskCompletedCount,
          ],
          itemStyle: { color: '#409eff' },
        },
      ],
    })
  }
  if (trendChartRef.value) {
    trendChart = trendChart || echarts.init(trendChartRef.value)
    trendChart.setOption({
      title: { text: '按日租赁与工单趋势', left: 'center', textStyle: { fontSize: 14 } },
      tooltip: { trigger: 'axis' },
      legend: { bottom: 0 },
      grid: { left: 40, right: 20, top: 50, bottom: 50 },
      xAxis: { type: 'category', data: data.dailyTrend.map((item) => item.date) },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          name: '租赁次数',
          type: 'line',
          smooth: true,
          data: data.dailyTrend.map((item) => item.rentalCount),
        },
        {
          name: '维修工单数',
          type: 'line',
          smooth: true,
          data: data.dailyTrend.map((item) => item.workOrderCount),
        },
      ],
    })
  }
}

async function load() {
  loading.value = true
  try {
    overview.value = await apiGet<DashboardOverviewVO>('/dashboard/overview', {
      startDate: startDate.value,
      endDate: endDate.value,
    })
    await nextTick()
    renderCharts()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  } finally {
    loading.value = false
  }
}

function handleResize() {
  workOrderChart?.resize()
  stationChart?.resize()
  dispatchChart?.resize()
  trendChart?.resize()
}

onMounted(async () => {
  window.addEventListener('resize', handleResize)
  await load()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  workOrderChart?.dispose()
  stationChart?.dispose()
  dispatchChart?.dispose()
  trendChart?.dispose()
})
</script>

<template>
  <div class="dashboard" v-loading="loading">
    <div class="toolbar">
      <div>
        <h2>运营数据看板</h2>
        <p>按统计周期查看车辆使用、故障、站点供需和调度数据。</p>
      </div>
      <el-space wrap>
        <el-date-picker
          v-model="startDate"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="开始日期"
        />
        <span>至</span>
        <el-date-picker
          v-model="endDate"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="结束日期"
        />
        <el-button type="primary" @click="load">查询</el-button>
      </el-space>
    </div>

    <template v-if="overview">
      <div class="stat-grid">
        <el-card shadow="never">
          <div class="stat-label">车辆总数</div>
          <div class="stat-value">{{ overview.totalVehicles }}</div>
          <div class="stat-note">当前登记车辆（快照）</div>
        </el-card>
        <el-card shadow="never">
          <div class="stat-label">可用车辆</div>
          <div class="stat-value">{{ overview.availableVehicles }}</div>
          <div class="stat-note">状态为可用的车辆（快照）</div>
        </el-card>
        <el-card shadow="never">
          <div class="stat-label">使用中车辆</div>
          <div class="stat-value">{{ overview.inUseVehicles }}</div>
          <div class="stat-note">状态为使用中的车辆（快照）</div>
        </el-card>
        <el-card shadow="never">
          <div class="stat-label">故障车辆</div>
          <div class="stat-value">{{ overview.faultVehicles }}</div>
          <div class="stat-note">状态为故障的车辆（快照）</div>
        </el-card>
        <el-card shadow="never">
          <div class="stat-label">车辆使用率</div>
          <div class="stat-value">{{ overview.vehicleUsageRate.toFixed(2) }}%</div>
          <div class="stat-note">统计期内有租赁记录车辆数 / 非停用车辆数</div>
        </el-card>
        <el-card shadow="never">
          <div class="stat-label">故障频次</div>
          <div class="stat-value">{{ overview.faultFrequency }}</div>
          <div class="stat-note">统计期内创建的维修工单数</div>
        </el-card>
        <el-card shadow="never">
          <div class="stat-label">工单完成率</div>
          <div class="stat-value">{{ overview.workOrderCompletionRate.toFixed(2) }}%</div>
          <div class="stat-note">统计期内创建工单中已完成占比</div>
        </el-card>
        <el-card shadow="never">
          <div class="stat-label">调度完成率</div>
          <div class="stat-value">{{ overview.dispatchCompletionRate.toFixed(2) }}%</div>
          <div class="stat-note">统计期内创建任务中已完成占比</div>
        </el-card>
      </div>

      <div class="chart-grid">
        <el-card shadow="never">
          <div ref="workOrderChartRef" class="chart"></div>
        </el-card>
        <el-card shadow="never">
          <div ref="stationChartRef" class="chart"></div>
        </el-card>
        <el-card shadow="never">
          <div ref="dispatchChartRef" class="chart"></div>
        </el-card>
        <el-card shadow="never" class="chart-wide">
          <div ref="trendChartRef" class="chart"></div>
        </el-card>
      </div>
      <p class="note">
        统计口径（Q-10 /
        ADR-012）：车辆总数、可用/使用中/故障车辆和站点库存为当前快照，仅受区域筛选影响；
        使用率、故障频次、工单完成率、调度完成率和按日趋势按所选日期范围统计，分母为 0 时显示 0。
      </p>
    </template>

    <el-empty v-else description="暂无看板数据" />
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.toolbar h2 {
  margin: 0 0 6px;
  font-size: 20px;
}

.toolbar p,
.note {
  margin: 0;
  color: #909399;
  font-size: 12px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
}

.stat-label {
  color: #909399;
  font-size: 13px;
}

.stat-value {
  margin: 8px 0;
  font-size: 28px;
  font-weight: 600;
  color: #303133;
}

.stat-note {
  font-size: 12px;
  color: #c0c4cc;
}

.chart-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
  gap: 16px;
}

.chart-wide {
  grid-column: 1 / -1;
}

.chart {
  width: 100%;
  height: 300px;
}
</style>
