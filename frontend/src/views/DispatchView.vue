<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import { apiGet, apiPost, getErrorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import type {
  AlertVO,
  DispatchPlanGenerateVO,
  DispatchPlanVO,
  DispatchTaskVO,
  PageResult,
  StationInventoryVO,
} from '@/types'

const auth = useAuthStore()
const loading = ref(false)
const inventory = ref<StationInventoryVO[]>([])
const plans = ref<DispatchPlanVO[]>([])
const tasks = ref<DispatchTaskVO[]>([])
const alerts = ref<AlertVO[]>([])

const canViewDispatch = computed(() => auth.hasPermission('dispatch:view'))
const canGenerate = computed(() => auth.hasPermission('dispatch:generate'))
const canConfirm = computed(() => auth.hasPermission('dispatch:confirm'))
const canManageTask = computed(() => auth.hasPermission('dispatch:task'))
const canExecuteTask = computed(
  () => auth.hasPermission('dispatch:execute') || auth.hasPermission('dispatch:task'),
)
const canListAlerts = computed(() => auth.hasPermission('alert:list'))
const canCreateAlert = computed(() => auth.hasPermission('alert:create'))
const canHandleAlert = computed(() => auth.hasPermission('alert:handle'))

const generateDialog = reactive({
  visible: false,
  shortageThreshold: undefined as number | undefined,
  surplusThreshold: undefined as number | undefined,
  minBatteryLevel: undefined as number | undefined,
})

const alertDialog = reactive({
  visible: false,
  vehicleId: undefined as number | undefined,
  areaId: undefined as number | undefined,
  description: '',
})

const planStatusLabels: Record<string, string> = {
  DRAFT: '草稿',
  CONFIRMED: '已确认',
  REJECTED: '已驳回',
  CANCELLED: '已取消',
}

const alertStatusLabels: Record<string, string> = {
  OPEN: '待处理',
  CONFIRMED: '已确认',
  HANDLED: '已处理',
  DISMISSED: '已撤销',
}

const taskStatusLabels: Record<string, string> = {
  PENDING: '待执行',
  IN_PROGRESS: '执行中',
  COMPLETED: '已完成',
  FAILED: '失败',
}

function planStatusText(status: string): string {
  return planStatusLabels[status] || status
}

function taskStatusText(status: string): string {
  return taskStatusLabels[status] || status
}

function alertStatusText(status: string): string {
  return alertStatusLabels[status] || status
}

async function loadInventory() {
  if (!canViewDispatch.value) return
  try {
    inventory.value = await apiGet<StationInventoryVO[]>('/dispatch/inventory')
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadPlans() {
  if (!canViewDispatch.value) return
  try {
    const page = await apiGet<PageResult<DispatchPlanVO>>('/dispatch/plans', { page: 1, size: 100 })
    plans.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadTasks() {
  if (!canViewDispatch.value) return
  try {
    const page = await apiGet<PageResult<DispatchTaskVO>>('/dispatch/tasks', { page: 1, size: 100 })
    tasks.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadAlerts() {
  if (!canListAlerts.value) return
  try {
    const page = await apiGet<PageResult<AlertVO>>('/alerts', { page: 1, size: 100 })
    alerts.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadAll() {
  loading.value = true
  try {
    await Promise.all([loadInventory(), loadPlans(), loadTasks(), loadAlerts()])
  } finally {
    loading.value = false
  }
}

async function createTasks(plan: DispatchPlanVO) {
  try {
    await ElMessageBox.confirm('根据该已确认方案生成调度任务？', '生成调度任务', {
      type: 'warning',
    })
    const created = await apiPost<DispatchTaskVO[]>(`/dispatch/plans/${plan.id}/tasks`)
    ElMessage.success(`已生成 ${created.length} 条调度任务`)
    await Promise.all([loadTasks(), loadPlans()])
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

async function assignTask(task: DispatchTaskVO) {
  try {
    const { value } = await ElMessageBox.prompt('请输入执行人用户 ID', '指派调度任务', {
      inputValue: String(auth.user?.id ?? ''),
      inputPattern: /^\d+$/,
      inputErrorMessage: '请输入数字 ID',
    })
    await apiPost<DispatchTaskVO>(`/dispatch/tasks/${task.id}/assign`, {
      assigneeId: Number(value),
    })
    ElMessage.success('任务已指派')
    await loadTasks()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

async function startTask(task: DispatchTaskVO) {
  try {
    await apiPost<DispatchTaskVO>(`/dispatch/tasks/${task.id}/start`)
    ElMessage.success('任务已开始执行')
    await loadTasks()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function completeTask(task: DispatchTaskVO) {
  try {
    const { value } = await ElMessageBox.prompt('请输入执行结果备注（可选）', '完成调度任务', {
      inputValue: '',
    })
    await apiPost<DispatchTaskVO>(`/dispatch/tasks/${task.id}/complete`, {
      resultRemark: value?.trim() || undefined,
    })
    ElMessage.success('任务已完成，车辆与库存已回填')
    await Promise.all([loadTasks(), loadInventory()])
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

async function failTask(task: DispatchTaskVO) {
  try {
    const { value } = await ElMessageBox.prompt('请输入失败原因', '标记调度任务失败', {
      inputValidator: (input) => Boolean(input && input.trim()) || '失败原因不能为空',
    })
    await apiPost<DispatchTaskVO>(`/dispatch/tasks/${task.id}/fail`, { resultRemark: value })
    ElMessage.success('任务已标记失败，库存保持不变')
    await loadTasks()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

function openGenerateDialog() {
  generateDialog.shortageThreshold = undefined
  generateDialog.surplusThreshold = undefined
  generateDialog.minBatteryLevel = undefined
  generateDialog.visible = true
}

async function submitGenerate() {
  const overrides: Record<string, number> = {}
  if (generateDialog.shortageThreshold != null) {
    overrides.shortageThreshold = generateDialog.shortageThreshold
  }
  if (generateDialog.surplusThreshold != null) {
    overrides.surplusThreshold = generateDialog.surplusThreshold
  }
  if (generateDialog.minBatteryLevel != null) {
    overrides.minBatteryLevel = generateDialog.minBatteryLevel
  }
  const body = Object.keys(overrides).length > 0 ? { ruleOverrides: overrides } : {}
  try {
    const result = await apiPost<DispatchPlanGenerateVO>('/dispatch/plans/generate', body)
    if (result.plan) {
      ElMessage.success(result.message)
      generateDialog.visible = false
      await Promise.all([loadPlans(), loadInventory()])
    } else {
      ElMessage.warning(result.message)
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function confirmPlan(plan: DispatchPlanVO) {
  try {
    await ElMessageBox.confirm(
      '确认该调度方案？确认后仅代表建议通过，不会自动移动车辆。',
      '确认方案',
      {
        type: 'warning',
      },
    )
    await apiPost<DispatchPlanVO>(`/dispatch/plans/${plan.id}/confirm`, {})
    ElMessage.success('方案已确认')
    await loadPlans()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

async function rejectPlan(plan: DispatchPlanVO) {
  try {
    const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回调度方案', {
      inputValidator: (input) => Boolean(input && input.trim()) || '驳回原因不能为空',
    })
    await apiPost<DispatchPlanVO>(`/dispatch/plans/${plan.id}/reject`, { reason: value })
    ElMessage.success('方案已驳回')
    await loadPlans()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

function openAlertDialog() {
  alertDialog.vehicleId = undefined
  alertDialog.areaId = undefined
  alertDialog.description = ''
  alertDialog.visible = true
}

async function submitAlert() {
  if (!alertDialog.vehicleId || !alertDialog.description.trim()) {
    ElMessage.warning('请填写车辆 ID 和告警描述')
    return
  }
  try {
    await apiPost<AlertVO>('/alerts', {
      alertType: 'CHARGING_ANOMALY',
      vehicleId: alertDialog.vehicleId,
      areaId: alertDialog.areaId,
      description: alertDialog.description.trim(),
    })
    ElMessage.success('充电异常已登记')
    alertDialog.visible = false
    await loadAlerts()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function handleAlert(alert: AlertVO, status: string) {
  try {
    let handleResult: string | undefined
    if (status === 'HANDLED') {
      const { value } = await ElMessageBox.prompt('请输入处理结果', '处理告警', {
        inputValidator: (input) => Boolean(input && input.trim()) || '处理结果不能为空',
      })
      handleResult = value
    } else if (status === 'DISMISSED') {
      await ElMessageBox.confirm('确认撤销该告警？', '撤销告警', { type: 'warning' })
    }
    await apiPost<AlertVO>(`/alerts/${alert.id}/handle`, { status, handleResult })
    ElMessage.success('告警状态已更新')
    await loadAlerts()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

onMounted(async () => {
  await loadAll()
})
</script>

<template>
  <div class="dispatch-view" v-loading="loading">
    <div class="toolbar">
      <div>
        <h2>调度与安全监管</h2>
        <p>站点库存、规则化调度建议与违停/充电安全告警。</p>
      </div>
      <el-button type="primary" plain @click="loadAll">刷新</el-button>
    </div>

    <el-card shadow="never">
      <el-tabs>
        <el-tab-pane v-if="canViewDispatch" label="站点库存">
          <el-table :data="inventory" stripe>
            <el-table-column prop="areaId" label="站点 ID" width="80" />
            <el-table-column prop="areaName" label="站点名称" min-width="140" />
            <el-table-column prop="capacity" label="容量" width="80" />
            <el-table-column prop="total" label="总数" width="80" />
            <el-table-column prop="available" label="可用" width="80" />
            <el-table-column prop="reserved" label="已预约" width="80" />
            <el-table-column prop="inUse" label="使用中" width="80" />
            <el-table-column prop="fault" label="故障" width="80" />
            <el-table-column prop="lowBattery" label="低电量" width="80" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canViewDispatch" label="调度方案">
          <div class="pane-toolbar">
            <el-button v-if="canGenerate" type="primary" @click="openGenerateDialog"
              >生成调度建议</el-button
            >
          </div>
          <el-table :data="plans" stripe>
            <el-table-column type="expand">
              <template #default="{ row }">
                <el-table :data="row.items" size="small">
                  <el-table-column prop="fromAreaId" label="调出站点" width="90" />
                  <el-table-column prop="toAreaId" label="调入站点" width="90" />
                  <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
                  <el-table-column prop="reason" label="依据" min-width="220" />
                </el-table>
              </template>
            </el-table-column>
            <el-table-column prop="planNo" label="方案编号" min-width="170" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag
                  :type="
                    row.status === 'CONFIRMED'
                      ? 'success'
                      : row.status === 'REJECTED'
                        ? 'danger'
                        : 'info'
                  "
                >
                  {{ planStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="triggerReason" label="生成依据" min-width="260" />
            <el-table-column prop="generatedAt" label="生成时间" min-width="170" />
            <el-table-column label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <template v-if="canConfirm && row.status === 'DRAFT'">
                  <el-button size="small" type="success" @click="confirmPlan(row)">确认</el-button>
                  <el-button size="small" type="danger" @click="rejectPlan(row)">驳回</el-button>
                </template>
                <template v-else-if="canManageTask && row.status === 'CONFIRMED'">
                  <el-button size="small" type="primary" @click="createTasks(row)"
                    >生成任务</el-button
                  >
                </template>
                <span v-else>{{ row.rejectReason || '-' }}</span>
              </template>
            </el-table-column>
          </el-table>
          <p class="tip">
            系统仅生成可解释的调度建议，确认后生成调度任务，由运维人工执行并回填站点库存；阈值可在“生成调度建议”中临时覆盖。
          </p>
        </el-tab-pane>

        <el-tab-pane v-if="canViewDispatch" label="调度任务">
          <el-table :data="tasks" stripe>
            <el-table-column prop="taskNo" label="任务编号" min-width="170" />
            <el-table-column prop="planId" label="方案 ID" width="90" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column prop="fromAreaId" label="调出站点" width="90" />
            <el-table-column prop="toAreaId" label="调入站点" width="90" />
            <el-table-column prop="assigneeId" label="执行人" width="90" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag
                  :type="
                    row.status === 'COMPLETED'
                      ? 'success'
                      : row.status === 'FAILED'
                        ? 'danger'
                        : row.status === 'IN_PROGRESS'
                          ? 'warning'
                          : 'info'
                  "
                >
                  {{ taskStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="resultRemark" label="执行结果" min-width="180" />
            <el-table-column label="操作" width="280" fixed="right">
              <template #default="{ row }">
                <template v-if="row.status === 'PENDING'">
                  <el-button v-if="canManageTask" size="small" @click="assignTask(row)"
                    >指派</el-button
                  >
                  <el-button
                    v-if="canExecuteTask"
                    size="small"
                    type="primary"
                    @click="startTask(row)"
                    >开始执行</el-button
                  >
                </template>
                <template v-else-if="row.status === 'IN_PROGRESS' && canExecuteTask">
                  <el-button size="small" type="success" @click="completeTask(row)">完成</el-button>
                  <el-button size="small" type="danger" @click="failTask(row)">标记失败</el-button>
                </template>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canListAlerts" label="安全告警">
          <div class="pane-toolbar">
            <el-button v-if="canCreateAlert" type="primary" @click="openAlertDialog"
              >登记充电异常</el-button
            >
          </div>
          <el-table :data="alerts" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="alertType" label="类型" min-width="150" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column prop="description" label="描述" min-width="200" />
            <el-table-column prop="detectedAt" label="发现时间" min-width="170" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 'OPEN' ? 'warning' : 'info'">{{
                  alertStatusText(row.status)
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="handleResult" label="处理结果" min-width="180" />
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <template v-if="canHandleAlert && ['OPEN', 'CONFIRMED'].includes(row.status)">
                  <el-button
                    v-if="row.status === 'OPEN'"
                    size="small"
                    @click="handleAlert(row, 'CONFIRMED')"
                    >确认</el-button
                  >
                  <el-button size="small" type="success" @click="handleAlert(row, 'HANDLED')"
                    >处理</el-button
                  >
                  <el-button size="small" @click="handleAlert(row, 'DISMISSED')">撤销</el-button>
                </template>
                <span v-else>-</span>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="generateDialog.visible" title="生成调度建议" width="500px">
      <el-form label-width="120px">
        <el-form-item label="缺车阈值（可选）">
          <el-input-number v-model="generateDialog.shortageThreshold" :min="0" />
        </el-form-item>
        <el-form-item label="盈余阈值（可选）">
          <el-input-number v-model="generateDialog.surplusThreshold" :min="0" />
        </el-form-item>
        <el-form-item label="最低电量（可选）">
          <el-input-number v-model="generateDialog.minBatteryLevel" :min="0" :max="100" />
        </el-form-item>
      </el-form>
      <p class="tip">留空则使用后端默认阈值；盈余阈值不能小于缺车阈值。</p>
      <template #footer>
        <el-button @click="generateDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitGenerate">生成</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="alertDialog.visible" title="登记充电异常" width="480px">
      <el-form label-width="90px">
        <el-form-item label="车辆 ID">
          <el-input-number v-model="alertDialog.vehicleId" :min="1" />
        </el-form-item>
        <el-form-item label="区域 ID">
          <el-input-number v-model="alertDialog.areaId" :min="1" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="alertDialog.description" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="alertDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitAlert">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.dispatch-view {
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
}

.tip {
  margin-top: 12px;
}
</style>
