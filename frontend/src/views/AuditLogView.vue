<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { apiGet, getErrorMessage } from '@/api/http'
import type { AuditLogVO, PageResult } from '@/types'

const loading = ref(false)
const logs = ref<AuditLogVO[]>([])
const total = ref(0)
const query = reactive({
  page: 1,
  size: 20,
  bizType: '',
  action: '',
})

async function load() {
  loading.value = true
  try {
    const page = await apiGet<PageResult<AuditLogVO>>('/audit-logs', {
      page: query.page,
      size: query.size,
      bizType: query.bizType.trim() || undefined,
      action: query.action.trim() || undefined,
    })
    logs.value = page.list || []
    total.value = page.total || 0
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  void load()
}

function reset() {
  query.bizType = ''
  query.action = ''
  search()
}

onMounted(async () => {
  await load()
})
</script>

<template>
  <div class="audit-view" v-loading="loading">
    <div class="toolbar">
      <div>
        <h2>审计日志</h2>
        <p>查看用户、角色、车辆、区域、电池、工单、调度、告警等关键写操作记录。</p>
      </div>
      <el-button type="primary" plain @click="load">刷新</el-button>
    </div>

    <el-card shadow="never">
      <div class="filters">
        <el-input
          v-model="query.bizType"
          placeholder="业务类型，如 WORK_ORDER"
          clearable
          style="width: 200px"
        />
        <el-input
          v-model="query.action"
          placeholder="动作，如 CREATE"
          clearable
          style="width: 160px"
        />
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
      <el-table :data="logs" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="bizType" label="业务类型" width="140" />
        <el-table-column prop="bizId" label="业务 ID" width="90" />
        <el-table-column prop="action" label="动作" width="130" />
        <el-table-column label="状态变化" width="170">
          <template #default="{ row }">
            {{ row.fromStatus || '-' }} → {{ row.toStatus || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="operatorId" label="操作人" width="90" />
        <el-table-column prop="remark" label="备注" min-width="220" />
        <el-table-column prop="createdAt" label="时间" min-width="170" />
      </el-table>
      <el-pagination
        class="pager"
        layout="total, prev, pager, next"
        :total="total"
        :page-size="query.size"
        :current-page="query.page"
        @current-change="(page: number) => ((query.page = page), load())"
      />
    </el-card>
  </div>
</template>

<style scoped>
.audit-view {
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

.filters {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
