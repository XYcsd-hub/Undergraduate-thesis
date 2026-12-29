<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadFile } from 'element-plus'

import { apiGet, apiPost, apiUpload, getErrorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import type {
  BatterySwapVO,
  FaultReportVO,
  FileVO,
  InspectionVO,
  PageResult,
  WorkOrderDetailVO,
  WorkOrderVO,
} from '@/types'

const auth = useAuthStore()
const loading = ref(false)
const faults = ref<FaultReportVO[]>([])
const inspections = ref<InspectionVO[]>([])
const workOrders = ref<WorkOrderVO[]>([])
const swaps = ref<BatterySwapVO[]>([])

const canCreateFault = computed(() => auth.hasPermission('fault:create'))
const canReadFault = computed(
  () => auth.hasPermission('fault:read') || auth.hasPermission('fault:create'),
)
const canCreateInspection = computed(() => auth.hasPermission('inspection:create'))
const canListInspection = computed(() => auth.hasPermission('inspection:list'))
const canCreateWorkOrder = computed(() => auth.hasPermission('workorder:create'))
const canListWorkOrder = computed(() => auth.hasPermission('workorder:list'))
const canAssignWorkOrder = computed(() => auth.hasPermission('workorder:assign'))
const canHandleWorkOrder = computed(() => auth.hasPermission('workorder:handle'))
const canVerifyWorkOrder = computed(() => auth.hasPermission('workorder:verify'))
const canCreateSwap = computed(() => auth.hasPermission('batteryswap:create'))
const canListSwap = computed(() => auth.hasPermission('batteryswap:list'))

const faultPhotoFile = ref<File | null>(null)
const inspectionPhotoFile = ref<File | null>(null)

const faultDialog = reactive({
  visible: false,
  vehicleId: undefined as number | undefined,
  faultType: '',
  description: '',
})

const inspectionDialog = reactive({
  visible: false,
  vehicleId: undefined as number | undefined,
  inspectionResult: 'NORMAL',
  issueDescription: '',
})

const verifyDialog = reactive({
  visible: false,
  orderId: null as number | null,
  verifyResult: 'PASS',
  remark: '',
})

const workOrderDialog = reactive({
  visible: false,
  vehicleId: undefined as number | undefined,
  description: '',
})

const swapDialog = reactive({
  visible: false,
  vehicleId: undefined as number | undefined,
  oldBatteryId: undefined as number | undefined,
  newBatteryId: undefined as number | undefined,
  newBatteryLevel: undefined as number | undefined,
})

const detailDialog = reactive({
  visible: false,
  workOrder: null as WorkOrderVO | null,
  logs: [] as WorkOrderDetailVO['logs'],
})

const workOrderStatuses: Record<string, string> = {
  PENDING: '待受理',
  ASSIGNED: '已指派',
  REPAIRING: '维修中',
  PENDING_VERIFY: '待验收',
  COMPLETED: '已完成',
}

function workOrderStatusText(status: string): string {
  return workOrderStatuses[status] || status
}

async function loadFaults() {
  if (!canReadFault.value) return
  try {
    const page = await apiGet<PageResult<FaultReportVO>>('/fault-reports', { page: 1, size: 100 })
    faults.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadInspections() {
  if (!canListInspection.value) return
  try {
    const page = await apiGet<PageResult<InspectionVO>>('/inspections', { page: 1, size: 100 })
    inspections.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadWorkOrders() {
  if (!canListWorkOrder.value) return
  try {
    const page = await apiGet<PageResult<WorkOrderVO>>('/work-orders', { page: 1, size: 100 })
    workOrders.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadSwaps() {
  if (!canListSwap.value) return
  try {
    const page = await apiGet<PageResult<BatterySwapVO>>('/battery-swaps', { page: 1, size: 100 })
    swaps.value = page.list || []
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function loadAll() {
  loading.value = true
  try {
    await Promise.all([loadFaults(), loadInspections(), loadWorkOrders(), loadSwaps()])
  } finally {
    loading.value = false
  }
}

function openFaultDialog() {
  faultDialog.vehicleId = undefined
  faultDialog.faultType = ''
  faultDialog.description = ''
  faultPhotoFile.value = null
  faultDialog.visible = true
}

function onFaultPhotoChange(uploadFile: UploadFile) {
  faultPhotoFile.value = uploadFile.raw ?? null
}

function onFaultPhotoRemove() {
  faultPhotoFile.value = null
}

async function submitFault() {
  if (!faultDialog.vehicleId || !faultDialog.faultType.trim() || !faultDialog.description.trim()) {
    ElMessage.warning('请填写车辆、故障类型和描述')
    return
  }
  try {
    let photoFileId: number | undefined
    if (faultPhotoFile.value) {
      const uploaded = await apiUpload<FileVO>('/files', faultPhotoFile.value)
      photoFileId = uploaded.id
    }
    await apiPost<FaultReportVO>('/fault-reports', {
      vehicleId: faultDialog.vehicleId,
      faultType: faultDialog.faultType.trim(),
      description: faultDialog.description.trim(),
      photoFileId,
    })
    ElMessage.success('故障已上报，并已自动生成维修工单')
    faultDialog.visible = false
    await Promise.all([loadFaults(), loadWorkOrders()])
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openInspectionDialog() {
  inspectionDialog.vehicleId = undefined
  inspectionDialog.inspectionResult = 'NORMAL'
  inspectionDialog.issueDescription = ''
  inspectionPhotoFile.value = null
  inspectionDialog.visible = true
}

function onInspectionPhotoChange(uploadFile: UploadFile) {
  inspectionPhotoFile.value = uploadFile.raw ?? null
}

function onInspectionPhotoRemove() {
  inspectionPhotoFile.value = null
}

async function submitInspection() {
  if (!inspectionDialog.vehicleId) {
    ElMessage.warning('请填写车辆 ID')
    return
  }
  try {
    let photoFileId: number | undefined
    if (inspectionPhotoFile.value) {
      const uploaded = await apiUpload<FileVO>('/files', inspectionPhotoFile.value)
      photoFileId = uploaded.id
    }
    await apiPost<InspectionVO>('/inspections', {
      vehicleId: inspectionDialog.vehicleId,
      inspectionResult: inspectionDialog.inspectionResult,
      issueDescription: inspectionDialog.issueDescription.trim() || undefined,
      photoFileId,
    })
    ElMessage.success('巡检记录已提交')
    inspectionDialog.visible = false
    await loadInspections()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openWorkOrderDialog() {
  workOrderDialog.vehicleId = undefined
  workOrderDialog.description = ''
  workOrderDialog.visible = true
}

async function submitWorkOrder() {
  if (!workOrderDialog.vehicleId || !workOrderDialog.description.trim()) {
    ElMessage.warning('请填写车辆 ID 和工单描述')
    return
  }
  try {
    await apiPost<WorkOrderVO>('/work-orders', {
      vehicleId: workOrderDialog.vehicleId,
      sourceType: 'MANUAL',
      description: workOrderDialog.description.trim(),
    })
    ElMessage.success('维修工单已创建')
    workOrderDialog.visible = false
    await loadWorkOrders()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function assignWorkOrder(order: WorkOrderVO) {
  try {
    const { value } = await ElMessageBox.prompt('请输入处理人用户 ID', '指派维修工单', {
      inputValue: String(auth.user?.id ?? ''),
      inputPattern: /^\d+$/,
      inputErrorMessage: '请输入数字 ID',
    })
    await apiPost<WorkOrderVO>(`/work-orders/${order.id}/assign`, { assigneeId: Number(value) })
    ElMessage.success('工单已指派')
    await loadWorkOrders()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

async function transitionWorkOrder(order: WorkOrderVO, action: string) {
  try {
    let repairResult: string | undefined
    if (action === 'COMPLETE') {
      const { value } = await ElMessageBox.prompt('请填写维修结果', '完成维修', {
        inputValidator: (input) => Boolean(input && input.trim()) || '维修结果不能为空',
      })
      repairResult = value
    }
    await apiPost<WorkOrderVO>(`/work-orders/${order.id}/transitions`, {
      action,
      repairResult,
    })
    ElMessage.success('工单状态已更新')
    await Promise.all([loadWorkOrders(), loadFaults()])
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(getErrorMessage(error))
    }
  }
}

function openVerifyDialog(order: WorkOrderVO) {
  verifyDialog.orderId = order.id
  verifyDialog.verifyResult = 'PASS'
  verifyDialog.remark = ''
  verifyDialog.visible = true
}

async function submitVerify() {
  if (verifyDialog.orderId == null) return
  try {
    await apiPost<WorkOrderVO>(`/work-orders/${verifyDialog.orderId}/transitions`, {
      action: 'VERIFY',
      verifyResult: verifyDialog.verifyResult,
      remark: verifyDialog.remark.trim() || undefined,
    })
    ElMessage.success('验收结果已提交')
    verifyDialog.visible = false
    await Promise.all([loadWorkOrders(), loadFaults()])
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function showDetail(order: WorkOrderVO) {
  try {
    const detail = await apiGet<WorkOrderDetailVO>(`/work-orders/${order.id}`)
    detailDialog.workOrder = detail.workOrder
    detailDialog.logs = detail.logs || []
    detailDialog.visible = true
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openSwapDialog() {
  swapDialog.vehicleId = undefined
  swapDialog.oldBatteryId = undefined
  swapDialog.newBatteryId = undefined
  swapDialog.newBatteryLevel = undefined
  swapDialog.visible = true
}

async function submitSwap() {
  if (!swapDialog.vehicleId || !swapDialog.oldBatteryId || !swapDialog.newBatteryId) {
    ElMessage.warning('请填写车辆、原电池和新电池 ID')
    return
  }
  try {
    await apiPost<BatterySwapVO>('/battery-swaps', {
      vehicleId: swapDialog.vehicleId,
      oldBatteryId: swapDialog.oldBatteryId,
      newBatteryId: swapDialog.newBatteryId,
      newBatteryLevel: swapDialog.newBatteryLevel,
    })
    ElMessage.success('换电记录已保存')
    swapDialog.visible = false
    await loadSwaps()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

onMounted(async () => {
  await loadAll()
})
</script>

<template>
  <div class="maintenance" v-loading="loading">
    <div class="toolbar">
      <div>
        <h2>运维管理</h2>
        <p>故障上报、巡检、维修工单和换电记录。</p>
      </div>
      <el-button type="primary" plain @click="loadAll">刷新</el-button>
    </div>

    <el-card shadow="never">
      <el-tabs>
        <el-tab-pane v-if="canReadFault" label="故障上报">
          <div class="pane-toolbar">
            <el-button v-if="canCreateFault" type="primary" @click="openFaultDialog"
              >手工上报故障</el-button
            >
          </div>
          <el-table :data="faults" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column prop="faultType" label="类型" width="110" />
            <el-table-column prop="description" label="描述" min-width="200" />
            <el-table-column prop="reportedAt" label="上报时间" min-width="170" />
            <el-table-column prop="status" label="状态" width="130" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canListInspection" label="巡检记录">
          <div class="pane-toolbar">
            <el-button v-if="canCreateInspection" type="primary" @click="openInspectionDialog"
              >提交巡检</el-button
            >
          </div>
          <el-table :data="inspections" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column prop="inspectionResult" label="结果" width="100" />
            <el-table-column prop="issueDescription" label="问题描述" min-width="200" />
            <el-table-column prop="inspectionTime" label="巡检时间" min-width="170" />
            <el-table-column prop="inspectorId" label="巡检人" width="90" />
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canListWorkOrder" label="维修工单">
          <div class="pane-toolbar">
            <el-button v-if="canCreateWorkOrder" type="primary" @click="openWorkOrderDialog"
              >手工创建工单</el-button
            >
          </div>
          <el-table :data="workOrders" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="workOrderNo" label="工单编号" min-width="170" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column prop="sourceType" label="来源" width="110" />
            <el-table-column prop="description" label="描述" min-width="180" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 'COMPLETED' ? 'success' : 'info'">
                  {{ workOrderStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="assigneeId" label="处理人" width="90" />
            <el-table-column label="操作" width="300" fixed="right">
              <template #default="{ row }">
                <el-button size="small" @click="showDetail(row)">详情</el-button>
                <template v-if="canAssignWorkOrder && ['PENDING', 'ASSIGNED'].includes(row.status)">
                  <el-button size="small" type="primary" @click="assignWorkOrder(row)"
                    >指派</el-button
                  >
                </template>
                <template v-if="canHandleWorkOrder">
                  <el-button
                    v-if="row.status === 'PENDING'"
                    size="small"
                    @click="transitionWorkOrder(row, 'ACCEPT')"
                    >受理</el-button
                  >
                  <el-button
                    v-if="row.status === 'ASSIGNED'"
                    size="small"
                    type="warning"
                    @click="transitionWorkOrder(row, 'START')"
                    >开始维修</el-button
                  >
                  <el-button
                    v-if="row.status === 'REPAIRING'"
                    size="small"
                    type="warning"
                    @click="transitionWorkOrder(row, 'COMPLETE')"
                    >完成维修</el-button
                  >
                </template>
                <template v-if="canVerifyWorkOrder">
                  <el-button
                    v-if="row.status === 'PENDING_VERIFY'"
                    size="small"
                    type="success"
                    @click="openVerifyDialog(row)"
                    >验收</el-button
                  >
                  <el-button
                    v-if="row.status === 'COMPLETED'"
                    size="small"
                    @click="transitionWorkOrder(row, 'CLOSE')"
                    >关闭</el-button
                  >
                </template>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane v-if="canListSwap" label="换电记录">
          <div class="pane-toolbar">
            <el-button v-if="canCreateSwap" type="primary" @click="openSwapDialog"
              >提交换电</el-button
            >
          </div>
          <el-table :data="swaps" stripe>
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="vehicleId" label="车辆 ID" width="90" />
            <el-table-column prop="oldBatteryId" label="原电池 ID" width="100" />
            <el-table-column prop="newBatteryId" label="新电池 ID" width="100" />
            <el-table-column prop="newBatteryLevel" label="新电量" width="90" />
            <el-table-column prop="operatorId" label="操作人" width="90" />
            <el-table-column prop="swapTime" label="换电时间" min-width="170" />
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="faultDialog.visible" title="手工上报故障" width="500px">
      <el-form label-width="90px">
        <el-form-item label="车辆 ID">
          <el-input-number v-model="faultDialog.vehicleId" :min="1" />
        </el-form-item>
        <el-form-item label="故障类型">
          <el-input v-model="faultDialog.faultType" placeholder="例如 BRAKE" />
        </el-form-item>
        <el-form-item label="故障描述">
          <el-input v-model="faultDialog.description" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="故障照片">
          <el-upload
            :auto-upload="false"
            :limit="1"
            accept="image/jpeg,image/png,image/webp"
            list-type="picture"
            :on-change="onFaultPhotoChange"
            :on-remove="onFaultPhotoRemove"
          >
            <el-button size="small">选择图片（可选，≤5MB）</el-button>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="faultDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitFault">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="inspectionDialog.visible" title="提交巡检记录" width="500px">
      <el-form label-width="90px">
        <el-form-item label="车辆 ID">
          <el-input-number v-model="inspectionDialog.vehicleId" :min="1" />
        </el-form-item>
        <el-form-item label="巡检结果">
          <el-select v-model="inspectionDialog.inspectionResult" style="width: 100%">
            <el-option label="正常" value="NORMAL" />
            <el-option label="异常" value="ABNORMAL" />
          </el-select>
        </el-form-item>
        <el-form-item label="问题描述">
          <el-input v-model="inspectionDialog.issueDescription" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="巡检照片">
          <el-upload
            :auto-upload="false"
            :limit="1"
            accept="image/jpeg,image/png,image/webp"
            list-type="picture"
            :on-change="onInspectionPhotoChange"
            :on-remove="onInspectionPhotoRemove"
          >
            <el-button size="small">选择图片（可选，≤5MB）</el-button>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="inspectionDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitInspection">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="workOrderDialog.visible" title="手工创建维修工单" width="500px">
      <el-form label-width="90px">
        <el-form-item label="车辆 ID">
          <el-input-number v-model="workOrderDialog.vehicleId" :min="1" />
        </el-form-item>
        <el-form-item label="工单描述">
          <el-input v-model="workOrderDialog.description" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="workOrderDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitWorkOrder">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="swapDialog.visible" title="提交换电记录" width="500px">
      <el-form label-width="100px">
        <el-form-item label="车辆 ID">
          <el-input-number v-model="swapDialog.vehicleId" :min="1" />
        </el-form-item>
        <el-form-item label="原电池 ID">
          <el-input-number v-model="swapDialog.oldBatteryId" :min="1" />
        </el-form-item>
        <el-form-item label="新电池 ID">
          <el-input-number v-model="swapDialog.newBatteryId" :min="1" />
        </el-form-item>
        <el-form-item label="新电池电量">
          <el-input-number v-model="swapDialog.newBatteryLevel" :min="0" :max="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="swapDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitSwap">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailDialog.visible" title="工单详情与状态留痕" width="620px">
      <template v-if="detailDialog.workOrder">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="工单编号">{{
            detailDialog.workOrder.workOrderNo
          }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{
            workOrderStatusText(detailDialog.workOrder.status)
          }}</el-descriptions-item>
          <el-descriptions-item label="车辆 ID">{{
            detailDialog.workOrder.vehicleId
          }}</el-descriptions-item>
          <el-descriptions-item label="处理人">{{
            detailDialog.workOrder.assigneeId ?? '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="描述" :span="2">{{
            detailDialog.workOrder.description
          }}</el-descriptions-item>
          <el-descriptions-item label="维修结果" :span="2">{{
            detailDialog.workOrder.repairResult || '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="验收结论" :span="2">{{
            detailDialog.workOrder.verifyResult || '-'
          }}</el-descriptions-item>
        </el-descriptions>
        <el-timeline class="timeline">
          <el-timeline-item
            v-for="(log, index) in detailDialog.logs"
            :key="index"
            :timestamp="log.createdAt"
          >
            {{ log.action }}：{{ log.fromStatus || '-' }} → {{ log.toStatus || '-' }}
            <span v-if="log.remark">（{{ log.remark }}）</span>
          </el-timeline-item>
        </el-timeline>
      </template>
    </el-dialog>

    <el-dialog v-model="verifyDialog.visible" title="工单验收" width="480px">
      <el-form label-width="90px">
        <el-form-item label="验收结论">
          <el-select v-model="verifyDialog.verifyResult" style="width: 100%">
            <el-option label="通过（车辆恢复可用）" value="PASS" />
            <el-option label="退回维修" value="FAIL" />
            <el-option label="无法维修（车辆停用）" value="SCRAP" />
          </el-select>
        </el-form-item>
        <el-form-item label="验收备注">
          <el-input v-model="verifyDialog.remark" type="textarea" :rows="3" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="verifyDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitVerify">提交验收</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.maintenance {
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

.toolbar p {
  margin: 0;
  color: #909399;
  font-size: 12px;
}

.pane-toolbar {
  margin-bottom: 12px;
}

.timeline {
  margin-top: 16px;
}
</style>
