import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { violationsApi, accidentsApi } from '@/features/incidents/api'
import { vehiclesApi } from '@/features/fleet/api'
import { accidentPayload, violationPayload } from '@/features/incidents/forms'
import { getErrorMessage, resetForm } from '@/shared/forms/fields'
import { resolveVehicleId } from '@/features/fleet/forms'
import { toShanghaiDateTime } from '@/shared/forms/datetime'

// Both role-specific templates use one set of event use cases and form state.
export function useIncidentWorkspace({ canManage = false } = {}) {

  const activeTab = ref('violations')
  const saving = ref(false)

  const violations = ref([])
  const vehicles = ref([])
  const violationSearchText = ref('')
  const violationFilterStatus = ref('')
  const violationFilterType = ref('')
  const violationAddDialogVisible = ref(false)
  const violationHandleDialogVisible = ref(false)
  const violationDetailDialogVisible = ref(false)
  const selectedViolation = ref(null)

  const newViolationForm = () => ({
    type: '',
    vehicleId: null,
    location: '',
    violationTime: toShanghaiDateTime(new Date()),
    description: ''
  })
  const violationForm = reactive(newViolationForm())

  const violationHandleForm = reactive({
    id: null,
    violationNumber: '',
    handlingResult: ''
  })

  const accidents = ref([])
  const accidentSearchText = ref('')
  const accidentFilterStatus = ref('')
  const accidentFilterType = ref('')
  const accidentDialogVisible = ref(false)
  const accidentAddDialogVisible = accidentDialogVisible
  const accidentDetailDialogVisible = ref(false)
  const accidentDialogTitle = ref('记录事故')
  const isAccidentEdit = ref(false)
  const selectedAccident = ref(null)

  const newAccidentForm = () => ({
    id: null,
    type: 'COLLISION',
    status: 'REPORTED',
    vehicleId: null,
    accidentTime: toShanghaiDateTime(new Date()),
    location: '',
    description: '',
    causeAnalysis: '',
    responsibility: '',
    estimatedCost: 0,
    handlingResult: ''
  })
  const accidentForm = reactive(newAccidentForm())

  const filteredViolations = computed(() => {
    return violations.value.filter(v => {
      const matchSearch = !violationSearchText.value ||
        v.violationNumber.includes(violationSearchText.value) ||
        (v.vehicleNumber && v.vehicleNumber.includes(violationSearchText.value))
      const matchStatus = !violationFilterStatus.value || v.status === violationFilterStatus.value
      const matchType = !violationFilterType.value || v.type === violationFilterType.value
      return matchSearch && matchStatus && matchType
    })
  })

  const filteredAccidents = computed(() => {
    return accidents.value.filter(a => {
      const matchSearch = !accidentSearchText.value ||
        a.accidentNumber.includes(accidentSearchText.value) ||
        (a.vehicleNumber && a.vehicleNumber.includes(accidentSearchText.value))
      const matchStatus = !accidentFilterStatus.value || a.status === accidentFilterStatus.value
      const matchType = !accidentFilterType.value || a.type === accidentFilterType.value
      return matchSearch && matchStatus && matchType
    })
  })

  const countViolationsByStatus = (status) => violations.value.filter(v => v.status === status).length
  const countAccidentsByStatus = (status) => accidents.value.filter(a => a.status === status).length

  const getViolationTypeTagType = (type) => {
    const types = {
      ILLEGAL_PARKING: 'danger',
      SPEEDING: 'warning',
      WRONG_AREA: 'warning',
      RUSHING_RED_LIGHT: 'danger',
      TRESPASSING: 'danger'
    }
    return types[type] || 'info'
  }

  const getViolationTypeText = (type) => {
    const texts = {
      ILLEGAL_PARKING: '违规停车',
      SPEEDING: '超速行驶',
      WRONG_AREA: '区域外行驶',
      RUSHING_RED_LIGHT: '闯红灯',
      TRESPASSING: '闯入禁区'
    }
    return texts[type] || type
  }

  const getViolationStatusTagType = (status) => {
    const types = {
      DETECTED: 'info',
      PENDING: 'warning',
      PROCESSING: 'primary',
      RESOLVED: 'success',
      EXPIRED: 'info'
    }
    return types[status] || 'info'
  }

  const getViolationStatusText = (status) => {
    const texts = {
      DETECTED: '已检测',
      PENDING: '待处理',
      PROCESSING: '处理中',
      RESOLVED: '已处理',
      EXPIRED: '已过期'
    }
    return texts[status] || status
  }

  const getAccidentTypeText = (type) => {
    const texts = {
      COLLISION: '碰撞',
      TURN_OVER: '侧翻',
      FIRE: '自燃',
      BATTERY_EXPLOSION: '电池爆炸',
      OTHER: '其他'
    }
    return texts[type] || type
  }

  const getAccidentStatusTagType = (status) => {
    const types = {
      REPORTED: 'info',
      INVESTIGATING: 'warning',
      RESPONSIBILITY_DETERMINED: 'primary',
      NEGOTIATING: 'warning',
      RESOLVED: 'success',
      CLOSED: 'info'
    }
    return types[status] || 'info'
  }

  const getAccidentStatusText = (status) => {
    const texts = {
      REPORTED: '已上报',
      INVESTIGATING: '调查中',
      RESPONSIBILITY_DETERMINED: '责任已认定',
      NEGOTIATING: '协商中',
      RESOLVED: '已解决',
      CLOSED: '已结案'
    }
    return texts[status] || status
  }

  const formatDateTime = (date) => {
    if (!date) return '-'
    return new Date(date).toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai' })
  }

  const handleTabChange = () => {}

  const showAddDialog = () => {
    if (activeTab.value === 'violations') {
      showViolationAddDialog()
    } else {
      showAccidentAddDialog()
    }
  }

  const showViolationAddDialog = () => {
    resetForm(violationForm, newViolationForm())
    violationAddDialogVisible.value = true
  }

  const handleViolationSave = async () => {
    if (saving.value) return
    saving.value = true
    try {
      await violationsApi.create(violationPayload(violationForm, vehicles.value))
      ElMessage.success(canManage ? '添加成功' : '上报成功')
      violationAddDialogVisible.value = false
      refreshData()
    } catch (error) {
      ElMessage.error(getErrorMessage(error, canManage ? '添加失败' : '上报失败'))
    } finally {
      saving.value = false
    }
  }

  const showViolationHandleDialog = (row) => {
    if (!canManage) return
    Object.assign(violationHandleForm, {
      id: row.id,
      violationNumber: row.violationNumber,
      handlingResult: ''
    })
    violationHandleDialogVisible.value = true
  }

  const handleViolation = async () => {
    if (!canManage) return
    try {
      const result = violationHandleForm.handlingResult.trim()
      if (!result) throw new Error('请填写处理结果')
      await violationsApi.handle(violationHandleForm.id, result, null)
      ElMessage.success('处理成功')
      violationHandleDialogVisible.value = false
      refreshData()
    } catch (error) {
      ElMessage.error(getErrorMessage(error, '处理失败'))
    }
  }

  const showViolationDetailDialog = (row) => {
    selectedViolation.value = row
    violationDetailDialogVisible.value = true
  }

  const handleViolationDelete = async (row) => {
    if (!canManage) return
    try {
      await ElMessageBox.confirm('确定要删除该违规记录吗？', '删除确认', {
        confirmButtonText: '确认',
        cancelButtonText: '取消',
        type: 'warning'
      })
      await violationsApi.delete(row.id)
      ElMessage.success('删除成功')
      refreshData()
    } catch (error) {
      if (error !== 'cancel' && error !== 'close') {
        ElMessage.error(getErrorMessage(error, '删除失败'))
      }
    }
  }

  const showAccidentAddDialog = () => {
    isAccidentEdit.value = false
    accidentDialogTitle.value = '记录事故'
    resetForm(accidentForm, newAccidentForm())
    accidentDialogVisible.value = true
  }

  const showAccidentEditDialog = (row) => {
    if (!canManage) return
    isAccidentEdit.value = true
    accidentDialogTitle.value = '编辑事故'
    resetForm(accidentForm, newAccidentForm(), {
      ...row, vehicleId: resolveVehicleId(row, vehicles.value), accidentTime: toShanghaiDateTime(row.accidentTime),
      estimatedCost: row.estimatedCost ?? 0
    })
    accidentDialogVisible.value = true
  }

  const handleAccidentSave = async () => {
    if (saving.value) return
    saving.value = true
    try {
      const payload = accidentPayload(accidentForm, vehicles.value, canManage && isAccidentEdit.value)
      if (canManage && isAccidentEdit.value) {
        await accidentsApi.update(accidentForm.id, payload)
        ElMessage.success('更新成功')
      } else {
        await accidentsApi.create(payload)
        ElMessage.success(canManage ? '记录成功' : '上报成功')
      }
      accidentDialogVisible.value = false
      refreshData()
    } catch (error) {
      ElMessage.error(getErrorMessage(error, '操作失败'))
    } finally {
      saving.value = false
    }
  }

  const showAccidentDetailDialog = (row) => {
    selectedAccident.value = row
    accidentDetailDialogVisible.value = true
  }

  const handleInsurance = async (row) => {
    if (!canManage) return
    try {
      await accidentsApi.update(row.id, { insuranceProcessed: true })
      ElMessage.success('保险理赔已记录')
      refreshData()
    } catch (error) {
      ElMessage.error(getErrorMessage(error, '操作失败'))
    }
  }

  const handleAccidentDelete = async (row) => {
    if (!canManage) return
    try {
      await ElMessageBox.confirm('确定要删除该事故记录吗？', '删除确认', {
        confirmButtonText: '确认',
        cancelButtonText: '取消',
        type: 'warning'
      })
      await accidentsApi.delete(row.id)
      ElMessage.success('删除成功')
      refreshData()
    } catch (error) {
      if (error !== 'cancel' && error !== 'close') {
        ElMessage.error(getErrorMessage(error, '删除失败'))
      }
    }
  }

  const refreshData = async () => {
    try {
      const [violationRes, accidentRes] = await Promise.all([
        violationsApi.getAll(),
        accidentsApi.getAll()
      ])
      if (violationRes.success) {
        violations.value = violationRes.data || []
      }
      if (accidentRes.success) {
        accidents.value = accidentRes.data || []
      }
    } catch (error) {
      ElMessage.error(getErrorMessage(error, '安全记录加载失败'))
    }
  }

  const loadVehicles = async () => {
    try {
      const res = await vehiclesApi.getAll()
      if (res.success) {
        vehicles.value = res.data || []
      }
    } catch (error) {
      ElMessage.error(getErrorMessage(error, '车辆选项加载失败'))
    }
  }

  onMounted(() => {
    loadVehicles()
    refreshData()
  })

  return {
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
    accidentAddDialogVisible,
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
  }
}
