<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { UploadFile } from 'element-plus'

import { apiDownload, apiGet, apiPost, apiPut, apiUpload, getErrorMessage } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import type { ImportResultVO, PageResult, PermissionVO, RoleInfo, UserVO } from '@/types'

const auth = useAuthStore()
const loading = ref(false)
const users = ref<UserVO[]>([])
const roles = ref<RoleInfo[]>([])
const permissions = ref<PermissionVO[]>([])

const canListUsers = computed(() => auth.hasPermission('sys:user:list'))
const canCreateUser = computed(() => auth.hasPermission('sys:user:create'))
const canUpdateUser = computed(() => auth.hasPermission('sys:user:update'))
const canChangeStatus = computed(() => auth.hasPermission('sys:user:status'))
const canListRoles = computed(() => auth.hasPermission('sys:role:list'))
const canCreateRole = computed(() => auth.hasPermission('sys:role:create'))
const canConfigureRole = computed(() => auth.hasPermission('sys:role:permission'))
const canListPermissions = computed(() => auth.hasPermission('sys:permission:list'))

const createUserDialog = reactive({
  visible: false,
  username: '',
  password: '',
  displayName: '',
  roleIds: [] as number[],
})

const assignRoleDialog = reactive({
  visible: false,
  userId: null as number | null,
  username: '',
  roleIds: [] as number[],
})

const createRoleDialog = reactive({
  visible: false,
  code: '',
  name: '',
  description: '',
})

const permissionsDialog = reactive({
  visible: false,
  roleId: null as number | null,
  roleName: '',
  permissionIds: [] as number[],
})

async function load() {
  loading.value = true
  try {
    const tasks: Promise<void>[] = []
    if (canListUsers.value) {
      tasks.push(
        apiGet<PageResult<UserVO>>('/users', { page: 1, size: 100 })
          .then((page) => {
            users.value = page.list || []
          })
          .catch((error) => {
            ElMessage.error(getErrorMessage(error))
          }),
      )
    } else {
      users.value = []
    }
    if (canListRoles.value) {
      tasks.push(
        apiGet<PageResult<RoleInfo>>('/roles', { page: 1, size: 100 })
          .then((page) => {
            roles.value = page.list || []
          })
          .catch((error) => {
            ElMessage.error(getErrorMessage(error))
          }),
      )
    } else {
      roles.value = []
    }
    if (canListPermissions.value) {
      tasks.push(
        apiGet<PermissionVO[]>('/permissions')
          .then((list) => {
            permissions.value = list || []
          })
          .catch((error) => {
            ElMessage.error(getErrorMessage(error))
          }),
      )
    } else {
      permissions.value = []
    }
    await Promise.all(tasks)
  } finally {
    loading.value = false
  }
}

async function downloadUserTemplate() {
  try {
    const blob = await apiDownload('/import/templates/user')
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = 'template-user.xlsx'
    link.click()
    URL.revokeObjectURL(url)
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function onUserImportChange(uploadFile: UploadFile) {
  if (!uploadFile.raw) return
  try {
    const result = await apiUpload<ImportResultVO>('/import/user', uploadFile.raw)
    const detail = result.errors.map((item) => `第 ${item.row} 行：${item.message}`).join('；')
    ElMessage({
      type: result.failed > 0 ? 'warning' : 'success',
      message: detail
        ? `导入完成：成功 ${result.success}，失败 ${result.failed}（${detail}）`
        : `导入完成：成功 ${result.success}`,
      duration: result.failed > 0 ? 8000 : 3000,
    })
    await load()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openCreateUser() {
  createUserDialog.username = ''
  createUserDialog.password = ''
  createUserDialog.displayName = ''
  createUserDialog.roleIds = []
  createUserDialog.visible = true
}

async function submitCreateUser() {
  if (
    !createUserDialog.username.trim() ||
    !createUserDialog.password ||
    !createUserDialog.displayName.trim()
  ) {
    ElMessage.warning('请填写用户名、密码和显示名称')
    return
  }
  try {
    const user = await apiPost<UserVO>('/users', {
      username: createUserDialog.username.trim(),
      password: createUserDialog.password,
      displayName: createUserDialog.displayName.trim(),
      roleIds: createUserDialog.roleIds,
    })
    ElMessage.success(`已创建用户 ${user.username}`)
    createUserDialog.visible = false
    await load()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openAssignRoles(user: UserVO) {
  assignRoleDialog.userId = user.id
  assignRoleDialog.username = user.username
  assignRoleDialog.roleIds = (user.roles || []).map((role) => role.id)
  assignRoleDialog.visible = true
}

async function submitAssignRoles() {
  if (assignRoleDialog.userId == null) {
    return
  }
  try {
    await apiPut<UserVO>(`/users/${assignRoleDialog.userId}/roles`, {
      roleIds: assignRoleDialog.roleIds,
    })
    ElMessage.success('角色已更新')
    assignRoleDialog.visible = false
    await load()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

async function toggleStatus(user: UserVO) {
  try {
    const nextStatus = user.status === 1 ? 0 : 1
    await apiPut<UserVO>(`/users/${user.id}/status`, { status: nextStatus })
    ElMessage.success(nextStatus === 1 ? '账号已启用' : '账号已停用')
    await load()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openCreateRole() {
  createRoleDialog.code = ''
  createRoleDialog.name = ''
  createRoleDialog.description = ''
  createRoleDialog.visible = true
}

async function submitCreateRole() {
  if (!createRoleDialog.code.trim() || !createRoleDialog.name.trim()) {
    ElMessage.warning('请填写角色编码和名称')
    return
  }
  try {
    const role = await apiPost<RoleInfo>('/roles', {
      code: createRoleDialog.code.trim(),
      name: createRoleDialog.name.trim(),
      description: createRoleDialog.description.trim(),
    })
    ElMessage.success(`已创建角色 ${role.code}`)
    createRoleDialog.visible = false
    await load()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

function openPermissions(role: RoleInfo) {
  permissionsDialog.roleId = role.id
  permissionsDialog.roleName = role.name
  permissionsDialog.permissionIds = [...(role.permissionIds || [])]
  permissionsDialog.visible = true
}

async function submitPermissions() {
  if (permissionsDialog.roleId == null) {
    return
  }
  try {
    await apiPut<RoleInfo>(`/roles/${permissionsDialog.roleId}/permissions`, {
      permissionIds: permissionsDialog.permissionIds,
    })
    ElMessage.success('角色权限已更新')
    permissionsDialog.visible = false
    await load()
  } catch (error) {
    ElMessage.error(getErrorMessage(error))
  }
}

onMounted(async () => {
  await load()
})
</script>

<template>
  <div class="user-admin" v-loading="loading">
    <div class="toolbar">
      <div>
        <h2>用户与权限管理</h2>
        <p>维护登录账号、角色、权限目录和角色授权。</p>
      </div>
      <el-button type="primary" plain @click="load">刷新</el-button>
    </div>

    <el-card shadow="never">
      <el-tabs>
        <el-tab-pane label="用户管理">
          <div class="pane-toolbar">
            <el-button v-if="canCreateUser" type="primary" @click="openCreateUser"
              >新建用户</el-button
            >
            <el-button v-if="canCreateUser" @click="downloadUserTemplate"
              >下载用户导入模板</el-button
            >
            <el-upload
              v-if="canCreateUser"
              class="inline-upload"
              :show-file-list="false"
              :auto-upload="false"
              accept=".xlsx"
              :on-change="onUserImportChange"
            >
              <el-button>导入用户 Excel</el-button>
            </el-upload>
          </div>
          <el-table :data="users" stripe>
            <el-table-column prop="id" label="ID" width="80" />
            <el-table-column prop="username" label="用户名" min-width="130" />
            <el-table-column prop="displayName" label="显示名称" min-width="130" />
            <el-table-column label="角色" min-width="200">
              <template #default="{ row }">
                <el-space wrap>
                  <el-tag v-for="role in row.roles" :key="role.id" size="small"
                    >{{ role.name }}（{{ role.code }}）</el-tag
                  >
                  <span v-if="!row.roles || row.roles.length === 0">-</span>
                </el-space>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'danger'">{{
                  row.status === 1 ? '启用' : '停用'
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="lastLoginAt" label="最近登录" min-width="170" />
            <el-table-column label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <el-button v-if="canUpdateUser" size="small" @click="openAssignRoles(row)"
                  >分配角色</el-button
                >
                <el-button
                  v-if="canChangeStatus"
                  size="small"
                  :type="row.status === 1 ? 'danger' : 'success'"
                  @click="toggleStatus(row)"
                >
                  {{ row.status === 1 ? '停用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="角色管理">
          <div class="pane-toolbar">
            <el-button v-if="canCreateRole" type="primary" @click="openCreateRole"
              >新建角色</el-button
            >
          </div>
          <el-table :data="roles" stripe>
            <el-table-column prop="id" label="ID" width="80" />
            <el-table-column prop="code" label="角色编码" min-width="120" />
            <el-table-column prop="name" label="角色名称" min-width="130" />
            <el-table-column prop="description" label="说明" min-width="180" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'">{{
                  row.status === 1 ? '启用' : '停用'
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="已授权限数" width="110">
              <template #default="{ row }">{{ row.permissionIds?.length || 0 }}</template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right">
              <template #default="{ row }">
                <el-button v-if="canConfigureRole" size="small" @click="openPermissions(row)"
                  >配置权限</el-button
                >
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="权限目录">
          <el-table :data="permissions" stripe>
            <el-table-column prop="id" label="ID" width="80" />
            <el-table-column prop="code" label="权限码" min-width="190" />
            <el-table-column prop="name" label="名称" min-width="180" />
            <el-table-column prop="permissionType" label="类型" width="90" />
            <el-table-column prop="routePath" label="路由" min-width="140" />
            <el-table-column prop="sortOrder" label="排序" width="80" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">{{ row.status === 1 ? '启用' : '停用' }}</template>
            </el-table-column>
          </el-table>
          <p class="tip">权限目录由 V2 种子脚本初始化；当前版本未提供权限项新增/编辑接口。</p>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="createUserDialog.visible" title="新建用户" width="480px">
      <el-form label-width="90px">
        <el-form-item label="用户名">
          <el-input v-model="createUserDialog.username" />
        </el-form-item>
        <el-form-item label="初始密码">
          <el-input v-model="createUserDialog.password" type="password" show-password />
        </el-form-item>
        <el-form-item label="显示名称">
          <el-input v-model="createUserDialog.displayName" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select
            v-model="createUserDialog.roleIds"
            multiple
            placeholder="可选择角色"
            style="width: 100%"
          >
            <el-option
              v-for="role in roles"
              :key="role.id"
              :label="`${role.name}（${role.code}）`"
              :value="role.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createUserDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitCreateUser">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="assignRoleDialog.visible"
      :title="`分配角色：${assignRoleDialog.username}`"
      width="460px"
    >
      <el-select
        v-model="assignRoleDialog.roleIds"
        multiple
        placeholder="选择角色"
        style="width: 100%"
      >
        <el-option
          v-for="role in roles"
          :key="role.id"
          :label="`${role.name}（${role.code}）`"
          :value="role.id"
        />
      </el-select>
      <template #footer>
        <el-button @click="assignRoleDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitAssignRoles">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="createRoleDialog.visible" title="新建角色" width="480px">
      <el-form label-width="90px">
        <el-form-item label="角色编码">
          <el-input v-model="createRoleDialog.code" placeholder="例如 OPS" />
        </el-form-item>
        <el-form-item label="角色名称">
          <el-input v-model="createRoleDialog.name" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="createRoleDialog.description" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createRoleDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitCreateRole">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="permissionsDialog.visible"
      :title="`配置角色权限：${permissionsDialog.roleName}`"
      width="560px"
    >
      <el-select
        v-model="permissionsDialog.permissionIds"
        multiple
        filterable
        placeholder="选择权限"
        style="width: 100%"
      >
        <el-option
          v-for="permission in permissions"
          :key="permission.id"
          :label="`${permission.name}（${permission.code}）`"
          :value="permission.id"
        />
      </el-select>
      <p class="tip">修改后，该角色用户在下一次请求即按新权限校验；重新登录后菜单权限同步刷新。</p>
      <template #footer>
        <el-button @click="permissionsDialog.visible = false">取消</el-button>
        <el-button type="primary" @click="submitPermissions">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.user-admin {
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
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.inline-upload {
  display: inline-flex;
}

.tip {
  margin-top: 12px;
}
</style>
