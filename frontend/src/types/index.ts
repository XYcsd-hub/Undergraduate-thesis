export interface ApiResponse<T> {
  code: number
  message: string
  data: T
  requestId?: string
}

export interface PageResult<T> {
  list: T[]
  total: number
  page: number
  size: number
}

export interface GeoPoint {
  lng: number
  lat: number
}

export interface RoleInfo {
  id: number
  code: string
  name: string
  description?: string
  status?: number
  permissionIds?: number[]
}

export interface UserVO {
  id: number
  username: string
  displayName: string
  status: number
  roles: RoleInfo[]
  lastLoginAt?: string | null
}

export interface LoginResponse {
  token: string
  expiresAt: string
  user: UserVO
  roles: string[]
  permissions: string[]
}

export interface CurrentUser {
  user: UserVO
  roles: string[]
  permissions: string[]
}

export interface PermissionVO {
  id: number
  code: string
  name: string
  permissionType: string
  parentId?: number | null
  routePath?: string | null
  sortOrder: number
  status: number
}

export interface AreaVO {
  id: number
  name: string
  areaType: string
  boundary: GeoPoint[]
  centerLng?: number | null
  centerLat?: number | null
  capacity?: number | null
  status: number
  sortOrder: number
}

export interface AreaMap {
  areas: AreaVO[]
}

export interface VehicleVO {
  id: number
  vehicleNo: string
  status: string
  batteryLevel?: number | null
  currentBatteryId?: number | null
  currentAreaId?: number | null
  longitude?: number | null
  latitude?: number | null
  locationUpdatedAt?: string | null
  dataSource?: string | null
  faultFlag: number
  faultCode?: string | null
}

export interface VehicleLiveVO {
  id: number
  vehicleNo: string
  status: string
  batteryLevel?: number | null
  longitude?: number | null
  latitude?: number | null
  locationUpdatedAt?: string | null
  dataSource?: string | null
  faultFlag: number
  currentAreaId?: number | null
  stale?: boolean
}

export interface BatteryVO {
  id: number
  batteryNo: string
  status?: string | null
  batteryLevel?: number | null
  remark?: string | null
}

export interface FileVO {
  id: number
  originalName: string
  contentType: string
  sizeBytes: number
  createdAt?: string | null
}

export interface ReservationVO {
  id: number
  userId: number
  vehicleId: number
  areaId?: number | null
  status: string
  reservedAt: string
  expiresAt: string
  cancelledAt?: string | null
  convertedAt?: string | null
}

export interface RentalVO {
  id: number
  userId: number
  vehicleId: number
  reservationId?: number | null
  status: string
  startAreaId?: number | null
  startLng?: number | null
  startLat?: number | null
  startTime: string
  endAreaId?: number | null
  endLng?: number | null
  endLat?: number | null
  endTime?: string | null
}

export interface RentalFinishVO {
  rental: RentalVO
  areaId?: number | null
  withinAllowedArea: boolean
  alertId?: number | null
  message: string
}

export interface FaultReportVO {
  id: number
  reporterId: number
  vehicleId: number
  faultType: string
  description: string
  longitude?: number | null
  latitude?: number | null
  photoFileId?: number | null
  reportedAt: string
  status: string
}

export interface InspectionVO {
  id: number
  inspectorId: number
  vehicleId: number
  areaId?: number | null
  inspectionTime: string
  inspectionResult: string
  issueDescription?: string | null
  photoFileId?: number | null
}

export interface WorkOrderVO {
  id: number
  workOrderNo: string
  vehicleId: number
  sourceType: string
  sourceId?: number | null
  description: string
  status: string
  assigneeId?: number | null
  creatorId: number
  acceptedAt?: string | null
  startedAt?: string | null
  completedAt?: string | null
  repairResult?: string | null
  verifiedBy?: number | null
  verifiedAt?: string | null
  verifyResult?: string | null
}

export interface WorkOrderLogVO {
  action: string
  fromStatus?: string | null
  toStatus?: string | null
  operatorId?: number | null
  remark?: string | null
  createdAt: string
}

export interface WorkOrderDetailVO {
  workOrder: WorkOrderVO
  logs: WorkOrderLogVO[]
}

export interface BatterySwapVO {
  id: number
  vehicleId: number
  oldBatteryId: number
  newBatteryId: number
  oldBatteryLevel?: number | null
  newBatteryLevel?: number | null
  operatorId: number
  areaId?: number | null
  longitude?: number | null
  latitude?: number | null
  swapTime: string
  remark?: string | null
}

export interface StationInventoryVO {
  areaId: number
  areaName: string
  capacity?: number | null
  total: number
  available: number
  reserved: number
  inUse: number
  fault: number
  lowBattery: number
}

export interface DispatchPlanItemVO {
  id: number
  fromAreaId: number
  toAreaId: number
  vehicleId: number
  reason?: string | null
}

export interface DispatchPlanVO {
  id: number
  planNo: string
  status: string
  triggerReason?: string | null
  generatedAt: string
  confirmedBy?: number | null
  confirmedAt?: string | null
  rejectedBy?: number | null
  rejectReason?: string | null
  items: DispatchPlanItemVO[]
}

export interface DispatchPlanGenerateVO {
  plan: DispatchPlanVO | null
  message: string
}

export interface AlertVO {
  id: number
  alertType: string
  vehicleId: number
  areaId?: number | null
  rentalId?: number | null
  longitude?: number | null
  latitude?: number | null
  detectedAt: string
  description?: string | null
  status: string
  handledBy?: number | null
  handledAt?: string | null
  handleResult?: string | null
}

export interface PeriodVO {
  startDate: string
  endDate: string
}

export interface WorkOrderStatsVO {
  total: number
  pending: number
  repairing: number
  completed: number
}

export interface DispatchStatsVO {
  planCount: number
  confirmedCount: number
  rejectedCount: number
  taskCount: number
  taskCompletedCount: number
}

export interface DailyTrendVO {
  date: string
  rentalCount: number
  workOrderCount: number
}

export interface DashboardOverviewVO {
  period: PeriodVO
  totalVehicles: number
  availableVehicles: number
  inUseVehicles: number
  faultVehicles: number
  vehicleUsageRate: number
  faultFrequency: number
  workOrderCompletionRate: number
  dispatchCompletionRate: number
  stationSupplyDemand: StationInventoryVO[]
  workOrderStats: WorkOrderStatsVO
  dispatchStats: DispatchStatsVO
  dailyTrend: DailyTrendVO[]
  generatedAt: string
}

export interface DispatchTaskVO {
  id: number
  taskNo: string
  planId: number
  itemId?: number | null
  vehicleId: number
  fromAreaId: number
  toAreaId: number
  assigneeId?: number | null
  status: string
  createdBy?: number | null
  startedAt?: string | null
  finishedAt?: string | null
  resultRemark?: string | null
  createdAt?: string | null
}

export interface AuditLogVO {
  id: number
  bizType: string
  bizId: number
  action: string
  fromStatus?: string | null
  toStatus?: string | null
  operatorId?: number | null
  remark?: string | null
  createdAt: string
}

export interface ImportResultVO {
  total: number
  success: number
  failed: number
  errors: Array<{ row: number; message: string }>
}
