<template>
  <div class="incidents">
    <div class="page-header">
      <h2>安全管理</h2>
      <div class="action-buttons">
        <el-button type="primary" @click="showAddDialog">
          <el-icon><Plus /></el-icon> {{ activeTab === 'violations' ? '添加违规' : '记录事故' }}
        </el-button>
        <el-button @click="refreshData">
          <el-icon><Refresh /></el-icon> 刷新
        </el-button>
      </div>
    </div>

    <el-tabs v-model="activeTab" @tab-change="handleTabChange" class="tabs-container">
      <el-tab-pane label="违规管理" name="violations">
        <div class="grid-container" style="margin-bottom: 20px;">
          <div class="stat-card">
            <div class="stat-value">{{ countViolationsByStatus('DETECTED') }}</div>
            <div class="stat-label">已检测</div>
          </div>
          <div class="stat-card">
            <div class="stat-value">{{ countViolationsByStatus('PENDING') }}</div>
            <div class="stat-label">待处理</div>
          </div>
          <div class="stat-card">
            <div class="stat-value">{{ countViolationsByStatus('PROCESSING') }}</div>
            <div class="stat-label">处理中</div>
          </div>
          <div class="stat-card">
            <div class="stat-value">{{ countViolationsByStatus('RESOLVED') }}</div>
            <div class="stat-label">已处理</div>
          </div>
        </div>

        <div class="filter-bar">
          <el-input v-model="violationSearchText" placeholder="搜索违规编号/车辆" class="search-input" clearable />
          <el-select v-model="violationFilterStatus" placeholder="状态筛选" clearable>
            <el-option label="全部" value="" />
            <el-option label="已检测" value="DETECTED" />
            <el-option label="待处理" value="PENDING" />
            <el-option label="处理中" value="PROCESSING" />
            <el-option label="已处理" value="RESOLVED" />
            <el-option label="已过期" value="EXPIRED" />
          </el-select>
          <el-select v-model="violationFilterType" placeholder="类型筛选" clearable>
            <el-option label="全部" value="" />
            <el-option label="违规停车" value="ILLEGAL_PARKING" />
            <el-option label="超速行驶" value="SPEEDING" />
            <el-option label="区域外行驶" value="WRONG_AREA" />
            <el-option label="闯红灯" value="RUSHING_RED_LIGHT" />
            <el-option label="闯入禁区" value="TRESPASSING" />
          </el-select>
        </div>

        <div class="table-container">
          <el-table :data="filteredViolations" stripe style="width: 100%">
            <el-table-column prop="violationNumber" label="违规编号" width="150" />
            <el-table-column prop="type" label="类型" width="120">
              <template #default="{ row }">
                <el-tag :type="getViolationTypeTagType(row.type)">{{ getViolationTypeText(row.type) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="getViolationStatusTagType(row.status)">{{ getViolationStatusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="vehicleNumber" label="车辆" width="100" />
            <el-table-column prop="location" label="位置" />
            <el-table-column prop="violationTime" label="违规时间" width="160">
              <template #default="{ row }">
                {{ formatDateTime(row.violationTime) }}
              </template>
            </el-table-column>
            <el-table-column prop="workOrderNumber" label="工单号" width="150" />
            <el-table-column label="操作" fixed="right" width="300">
              <template #default="{ row }">
                <el-button size="small" type="primary" @click="showViolationHandleDialog(row)">处理</el-button>
                <el-button size="small" type="info" @click="showViolationDetailDialog(row)">详情</el-button>
                <el-button size="small" type="danger" @click="handleViolationDelete(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>

      <el-tab-pane label="事故管理" name="accidents">
        <div class="grid-container" style="margin-bottom: 20px;">
          <div class="stat-card">
            <div class="stat-value">{{ countAccidentsByStatus('REPORTED') }}</div>
            <div class="stat-label">已上报</div>
          </div>
          <div class="stat-card">
            <div class="stat-value">{{ countAccidentsByStatus('INVESTIGATING') }}</div>
            <div class="stat-label">调查中</div>
          </div>
          <div class="stat-card">
            <div class="stat-value">{{ countAccidentsByStatus('RESPONSIBILITY_DETERMINED') }}</div>
            <div class="stat-label">已认定</div>
          </div>
          <div class="stat-card">
            <div class="stat-value">{{ countAccidentsByStatus('RESOLVED') }}</div>
            <div class="stat-label">已解决</div>
          </div>
        </div>

        <div class="filter-bar">
          <el-input v-model="accidentSearchText" placeholder="搜索事故编号/车辆" class="search-input" clearable />
          <el-select v-model="accidentFilterStatus" placeholder="状态筛选" clearable>
            <el-option label="全部" value="" />
            <el-option label="已上报" value="REPORTED" />
            <el-option label="调查中" value="INVESTIGATING" />
            <el-option label="责任已认定" value="RESPONSIBILITY_DETERMINED" />
            <el-option label="协商中" value="NEGOTIATING" />
            <el-option label="已解决" value="RESOLVED" />
            <el-option label="已结案" value="CLOSED" />
          </el-select>
          <el-select v-model="accidentFilterType" placeholder="类型筛选" clearable>
            <el-option label="全部" value="" />
            <el-option label="碰撞" value="COLLISION" />
            <el-option label="侧翻" value="TURN_OVER" />
            <el-option label="自燃" value="FIRE" />
                <el-option label="电池爆炸" value="BATTERY_EXPLOSION" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </div>

        <div class="table-container">
          <el-table :data="filteredAccidents" stripe style="width: 100%">
            <el-table-column prop="accidentNumber" label="事故编号" width="150" />
            <el-table-column prop="type" label="类型" width="100">
              <template #default="{ row }">
                <el-tag>{{ getAccidentTypeText(row.type) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="120">
              <template #default="{ row }">
                <el-tag :type="getAccidentStatusTagType(row.status)">{{ getAccidentStatusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="vehicleNumber" label="车辆" width="100" />
            <el-table-column prop="location" label="位置" />
            <el-table-column prop="accidentTime" label="事故时间" width="160">
              <template #default="{ row }">
                {{ formatDateTime(row.accidentTime) }}
              </template>
            </el-table-column>
            <el-table-column prop="estimatedCost" label="预估费用" width="100">
              <template #default="{ row }">
                {{ row.estimatedCost ? '¥' + row.estimatedCost : '-' }}
              </template>
            </el-table-column>
            <el-table-column label="操作" fixed="right" width="350">
              <template #default="{ row }">
                <el-button size="small" type="primary" @click="showAccidentEditDialog(row)">编辑</el-button>
                <el-button size="small" type="info" @click="showAccidentDetailDialog(row)">详情</el-button>
                <el-button size="small" type="success" @click="handleInsurance(row)" v-if="!row.insuranceProcessed">保险</el-button>
                <el-button size="small" type="danger" @click="handleAccidentDelete(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="violationAddDialogVisible" title="添加违规" width="600px" class="form-dialog">
      <el-form :model="violationForm" label-width="100px">
        <el-form-item label="违规类型">
          <el-select v-model="violationForm.type" placeholder="请选择违规类型" style="width: 100%">
            <el-option label="违规停车" value="ILLEGAL_PARKING" />
            <el-option label="超速行驶" value="SPEEDING" />
            <el-option label="区域外行驶" value="WRONG_AREA" />
            <el-option label="闯红灯" value="RUSHING_RED_LIGHT" />
            <el-option label="闯入禁区" value="TRESPASSING" />
          </el-select>
        </el-form-item>
        <el-form-item label="车辆">
          <el-select v-model="violationForm.vehicleId" placeholder="请选择车辆" filterable style="width: 100%">
            <el-option v-for="vehicle in vehicles" :key="vehicle.id" :label="vehicle.vehicleNumber" :value="vehicle.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="位置">
          <el-input v-model="violationForm.location" placeholder="请输入违规位置" />
        </el-form-item>
        <el-form-item label="违规时间">
          <el-date-picker v-model="violationForm.violationTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ssZ" placeholder="请选择违规时间" style="width: 100%" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="violationForm.description" type="textarea" placeholder="请输入违规描述" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="violationAddDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleViolationSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="violationHandleDialogVisible" title="处理违规" width="500px">
      <el-form :model="violationHandleForm" label-width="100px">
        <el-form-item label="违规编号">
          <span>{{ violationHandleForm.violationNumber }}</span>
        </el-form-item>
        <el-form-item label="处理结果">
          <el-input v-model="violationHandleForm.handlingResult" type="textarea" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="violationHandleDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleViolation">确认处理</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="violationDetailDialogVisible" title="违规详情" width="600px">
      <div class="detail-section" v-if="selectedViolation">
        <h4>基本信息</h4>
        <div class="detail-row">
          <span class="detail-label">违规编号:</span>
          <span class="detail-value">{{ selectedViolation.violationNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">类型:</span>
          <span class="detail-value"><el-tag>{{ getViolationTypeText(selectedViolation.type) }}</el-tag></span>
        </div>
        <div class="detail-row">
          <span class="detail-label">状态:</span>
          <span class="detail-value"><el-tag :type="getViolationStatusTagType(selectedViolation.status)">{{ getViolationStatusText(selectedViolation.status) }}</el-tag></span>
        </div>
        <div class="detail-row">
          <span class="detail-label">车辆:</span>
          <span class="detail-value">{{ selectedViolation.vehicleNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">位置:</span>
          <span class="detail-value">{{ selectedViolation.location }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">时间:</span>
          <span class="detail-value">{{ formatDateTime(selectedViolation.violationTime) }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">描述:</span>
          <span class="detail-value">{{ selectedViolation.description }}</span>
        </div>
        <div class="detail-row" v-if="selectedViolation.handlingResult">
          <span class="detail-label">处理结果:</span>
          <span class="detail-value">{{ selectedViolation.handlingResult }}</span>
        </div>
      </div>
    </el-dialog>

    <el-dialog v-model="accidentDialogVisible" :title="accidentDialogTitle" width="700px" class="form-dialog">
      <el-form :model="accidentForm" label-width="120px">
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="事故类型">
              <el-select v-model="accidentForm.type">
                <el-option label="碰撞" value="COLLISION" />
                <el-option label="侧翻" value="TURN_OVER" />
                <el-option label="自燃" value="FIRE" />
                <el-option label="电池爆炸" value="BATTERY_EXPLOSION" />
                <el-option label="其他" value="OTHER" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item v-if="isAccidentEdit" label="状态">
              <el-select v-model="accidentForm.status">
                <el-option label="已上报" value="REPORTED" />
                <el-option label="调查中" value="INVESTIGATING" />
                <el-option label="责任已认定" value="RESPONSIBILITY_DETERMINED" />
                <el-option label="协商中" value="NEGOTIATING" />
                <el-option label="已解决" value="RESOLVED" />
                <el-option label="已结案" value="CLOSED" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="车辆编号">
          <el-select v-model="accidentForm.vehicleId" placeholder="请选择车辆" filterable style="width: 100%">
            <el-option v-for="vehicle in vehicles" :key="vehicle.id" :label="vehicle.vehicleNumber" :value="vehicle.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="事故时间">
          <el-date-picker v-model="accidentForm.accidentTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ssZ" />
        </el-form-item>
        <el-form-item label="位置">
          <el-input v-model="accidentForm.location" />
        </el-form-item>
        <el-form-item label="事故描述">
          <el-input v-model="accidentForm.description" type="textarea" />
        </el-form-item>
        <el-form-item v-if="isAccidentEdit" label="原因分析">
          <el-input v-model="accidentForm.causeAnalysis" type="textarea" />
        </el-form-item>
        <el-form-item v-if="isAccidentEdit" label="处理结果">
          <el-input v-model="accidentForm.handlingResult" type="textarea" />
        </el-form-item>
        <el-row v-if="isAccidentEdit" :gutter="20">
          <el-col :span="12">
            <el-form-item label="责任认定">
              <el-input v-model="accidentForm.responsibility" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="预估费用">
              <el-input-number v-model="accidentForm.estimatedCost" :min="0" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="accidentDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="saving" @click="handleAccidentSave">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="accidentDetailDialogVisible" title="事故详情" width="700px">
      <div class="detail-section" v-if="selectedAccident">
        <h4>基本信息</h4>
        <div class="detail-row">
          <span class="detail-label">事故编号:</span>
          <span class="detail-value">{{ selectedAccident.accidentNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">类型:</span>
          <span class="detail-value"><el-tag>{{ getAccidentTypeText(selectedAccident.type) }}</el-tag></span>
        </div>
        <div class="detail-row">
          <span class="detail-label">状态:</span>
          <span class="detail-value"><el-tag :type="getAccidentStatusTagType(selectedAccident.status)">{{ getAccidentStatusText(selectedAccident.status) }}</el-tag></span>
        </div>
        <div class="detail-row">
          <span class="detail-label">车辆:</span>
          <span class="detail-value">{{ selectedAccident.vehicleNumber }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">位置:</span>
          <span class="detail-value">{{ selectedAccident.location }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">时间:</span>
          <span class="detail-value">{{ formatDateTime(selectedAccident.accidentTime) }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">描述:</span>
          <span class="detail-value">{{ selectedAccident.description }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">原因分析:</span>
          <span class="detail-value">{{ selectedAccident.causeAnalysis || '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">责任认定:</span>
          <span class="detail-value">{{ selectedAccident.responsibility || '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">预估费用:</span>
          <span class="detail-value">{{ selectedAccident.estimatedCost ? '¥' + selectedAccident.estimatedCost : '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">实际费用:</span>
          <span class="detail-value">{{ selectedAccident.actualCost ? '¥' + selectedAccident.actualCost : '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-label">保险理赔:</span>
          <span class="detail-value">{{ selectedAccident.insuranceProcessed ? '已处理' : '未处理' }}</span>
        </div>
        <div class="detail-row" v-if="selectedAccident.handlingResult">
          <span class="detail-label">处理结果:</span>
          <span class="detail-value">{{ selectedAccident.handlingResult }}</span>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { Plus, Refresh } from '@element-plus/icons-vue'
import { useIncidentWorkspace } from '@/features/incidents/useIncidentWorkspace'

const {
  activeTab,
  saving,
  violations,
  vehicles,
  violationSearchText,
  violationFilterStatus,
  violationFilterType,
  violationAddDialogVisible,
  violationHandleDialogVisible,
  violationDetailDialogVisible,
  selectedViolation,
  newViolationForm,
  violationForm,
  violationHandleForm,
  accidents,
  accidentSearchText,
  accidentFilterStatus,
  accidentFilterType,
  accidentDialogVisible,
  accidentDetailDialogVisible,
  accidentDialogTitle,
  isAccidentEdit,
  selectedAccident,
  newAccidentForm,
  accidentForm,
  filteredViolations,
  filteredAccidents,
  countViolationsByStatus,
  countAccidentsByStatus,
  getViolationTypeTagType,
  getViolationTypeText,
  getViolationStatusTagType,
  getViolationStatusText,
  getAccidentTypeText,
  getAccidentStatusTagType,
  getAccidentStatusText,
  formatDateTime,
  handleTabChange,
  showAddDialog,
  showViolationAddDialog,
  handleViolationSave,
  showViolationHandleDialog,
  handleViolation,
  showViolationDetailDialog,
  handleViolationDelete,
  showAccidentAddDialog,
  showAccidentEditDialog,
  handleAccidentSave,
  showAccidentDetailDialog,
  handleInsurance,
  handleAccidentDelete,
  refreshData,
  loadVehicles
} = useIncidentWorkspace({ canManage: true })
</script>

<style scoped>
.tabs-container {
  margin-top: 20px;
}

.detail-section {
  padding: 10px;
}

.detail-section h4 {
  margin-bottom: 15px;
  padding-bottom: 10px;
  border-bottom: 1px solid #e4e7ed;
}

.detail-row {
  display: flex;
  margin-bottom: 10px;
}

.detail-label {
  width: 100px;
  font-weight: 600;
  color: #606266;
}

.detail-value {
  flex: 1;
}
</style>
