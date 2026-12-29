package com.jinjiang.ebike.module.vehicle.service;

import java.time.LocalDateTime;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.area.service.AreaGeofenceService;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;
import com.jinjiang.ebike.module.vehicle.dto.VehicleChargingRequest;
import com.jinjiang.ebike.module.vehicle.dto.VehicleCreateRequest;
import com.jinjiang.ebike.module.vehicle.dto.VehicleLiveVO;
import com.jinjiang.ebike.module.vehicle.dto.VehicleStatusUpdateRequest;
import com.jinjiang.ebike.module.vehicle.dto.VehicleUpdateRequest;
import com.jinjiang.ebike.module.vehicle.dto.VehicleVO;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizBatteryMapper;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

@Service
public class VehicleService {

	public static final String STATUS_AVAILABLE = "AVAILABLE";

	private static final List<String> AREA_PRIORITY = List.of("STATION", "CHARGING", "PARKING", "NO_PARKING");

	private static final List<String> DATA_SOURCES = List.of("SIMULATED", "MANUAL", "DEVICE");

	private static final String BIZ_TYPE = "VEHICLE";

	private final BizVehicleMapper vehicleMapper;

	private final BizBatteryMapper batteryMapper;

	private final BizAreaMapper areaMapper;

	private final AreaGeofenceService geofenceService;

	private final OperationLogService operationLogService;

	private final long staleAfterSeconds;

	public VehicleService(BizVehicleMapper vehicleMapper, BizBatteryMapper batteryMapper, BizAreaMapper areaMapper,
			AreaGeofenceService geofenceService, OperationLogService operationLogService,
			@Value("${app.vehicle.stale-after-seconds:15}") long staleAfterSeconds) {
		this.vehicleMapper = vehicleMapper;
		this.batteryMapper = batteryMapper;
		this.areaMapper = areaMapper;
		this.geofenceService = geofenceService;
		this.operationLogService = operationLogService;
		this.staleAfterSeconds = staleAfterSeconds;
	}

	public PageResult<VehicleVO> list(PageQuery page, String keyword, Long areaId, String status, Integer faultFlag) {
		QueryWrapper<BizVehicle> query = new QueryWrapper<>();
		String normalizedKeyword = keyword == null ? "" : keyword.trim();
		if (!normalizedKeyword.isEmpty()) {
			query.like("vehicle_no", normalizedKeyword);
		}
		if (areaId != null) {
			query.eq("current_area_id", areaId);
		}
		String normalizedStatus = status == null ? "" : status.trim();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		if (faultFlag != null) {
			if (faultFlag != 0 && faultFlag != 1) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "故障标记只能为 0 或 1");
			}
			query.eq("fault_flag", faultFlag);
		}
		long total = this.vehicleMapper.selectCount(query);
		query.orderByAsc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<VehicleVO> list = this.vehicleMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	public List<VehicleLiveVO> listLive(Long areaId, String status, Integer batteryMin, Integer batteryMax,
			LocalDateTime updatedAfter) {
		if (batteryMin != null && (batteryMin < 0 || batteryMin > 100)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "最低电量必须在 0-100");
		}
		if (batteryMax != null && (batteryMax < 0 || batteryMax > 100)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "最高电量必须在 0-100");
		}
		if (batteryMin != null && batteryMax != null && batteryMin > batteryMax) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "最低电量不能大于最高电量");
		}
		QueryWrapper<BizVehicle> query = new QueryWrapper<>();
		if (areaId != null) {
			query.eq("current_area_id", areaId);
		}
		String normalizedStatus = status == null ? "" : status.trim();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		if (batteryMin != null) {
			query.ge("battery_level", batteryMin);
		}
		if (batteryMax != null) {
			query.le("battery_level", batteryMax);
		}
		if (updatedAfter != null) {
			query.ge("location_updated_at", updatedAfter);
		}
		query.orderByAsc("id");
		return this.vehicleMapper.selectList(query).stream().map(this::toLiveVO).toList();
	}

	@Transactional
	public VehicleLiveVO updateStatus(Long id, VehicleStatusUpdateRequest request) {
		BizVehicle existing = this.vehicleMapper.selectById(id);
		if (existing == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		if (request.longitude() == null || request.latitude() == null || request.batteryLevel() == null
				|| request.faultFlag() == null || request.reportedAt() == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "车辆状态必填字段不能为空");
		}
		if (request.longitude().compareTo(new java.math.BigDecimal("-180")) < 0
				|| request.longitude().compareTo(new java.math.BigDecimal("180")) > 0
				|| request.latitude().compareTo(new java.math.BigDecimal("-90")) < 0
				|| request.latitude().compareTo(new java.math.BigDecimal("90")) > 0) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "坐标超出有效范围");
		}
		if (request.batteryLevel() < 0 || request.batteryLevel() > 100) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "电量必须在 0-100");
		}
		if (request.faultFlag() != 0 && request.faultFlag() != 1) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "故障标记只能为 0 或 1");
		}
		String dataSource = request.dataSource() == null || request.dataSource().isBlank() ? "MANUAL"
				: request.dataSource().trim();
		if (!DATA_SOURCES.contains(dataSource)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的数据来源");
		}
		Long areaId = this.geofenceService.findContainingAreaId(request.longitude(), request.latitude(), AREA_PRIORITY);
		UpdateWrapper<BizVehicle> update = new UpdateWrapper<>();
		update.eq("id", id)
			.set("longitude", request.longitude())
			.set("latitude", request.latitude())
			.set("battery_level", request.batteryLevel())
			.set("fault_flag", request.faultFlag())
			.set("fault_code", request.faultCode())
			.set("data_source", dataSource)
			.set("location_updated_at", request.reportedAt())
			.set("current_area_id", areaId);
		this.vehicleMapper.update(null, update);
		this.operationLogService.record(BIZ_TYPE, id, "STATUS_UPDATE", null, null, null, "上报状态，来源：" + dataSource);
		BizVehicle updated = this.vehicleMapper.selectById(id);
		return toLiveVO(updated == null ? existing : updated);
	}

	@Transactional
	public VehicleVO create(VehicleCreateRequest request) {
		String vehicleNo = request.vehicleNo() == null ? "" : request.vehicleNo().trim();
		if (vehicleNo.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "车辆编号不能为空");
		}
		Long count = this.vehicleMapper.selectCount(new QueryWrapper<BizVehicle>().eq("vehicle_no", vehicleNo));
		if (count != null && count > 0) {
			throw new BusinessException(ErrorCode.CONFLICT, "车辆编号已存在");
		}
		if (request.currentBatteryId() != null) {
			validateBatteryAvailable(request.currentBatteryId(), null);
		}
		if (request.currentAreaId() != null) {
			validateAreaExists(request.currentAreaId());
		}
		BizVehicle vehicle = new BizVehicle();
		vehicle.setVehicleNo(vehicleNo);
		vehicle.setCurrentBatteryId(request.currentBatteryId());
		vehicle.setCurrentAreaId(request.currentAreaId());
		vehicle.setStatus(STATUS_AVAILABLE);
		vehicle.setFaultFlag(0);
		vehicle.setStatusUpdatedAt(LocalDateTime.now());
		this.vehicleMapper.insert(vehicle);
		this.operationLogService.record(BIZ_TYPE, vehicle.getId(), "CREATE", null, STATUS_AVAILABLE, null,
				"创建车辆：" + vehicleNo);
		return toVO(vehicle);
	}

	@Transactional
	public VehicleVO update(Long id, VehicleUpdateRequest request) {
		BizVehicle existing = this.vehicleMapper.selectById(id);
		if (existing == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		if (request.currentBatteryId() != null) {
			validateBatteryAvailable(request.currentBatteryId(), id);
			existing.setCurrentBatteryId(request.currentBatteryId());
		}
		if (request.currentAreaId() != null) {
			validateAreaExists(request.currentAreaId());
			existing.setCurrentAreaId(request.currentAreaId());
		}
		this.vehicleMapper.updateById(existing);
		this.operationLogService.record(BIZ_TYPE, id, "UPDATE", null, existing.getStatus(), null,
				"更新车辆：" + existing.getVehicleNo());
		return toVO(existing);
	}

	@Transactional
	public VehicleLiveVO startCharging(Long id, Long operatorId) {
		BizVehicle vehicle = lockVehicle(id);
		if (vehicle == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		if (!STATUS_AVAILABLE.equals(vehicle.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有可用车辆可以登记开始充电");
		}
		LocalDateTime now = LocalDateTime.now();
		int updated = this.vehicleMapper.update(null,
				new UpdateWrapper<BizVehicle>().eq("id", id)
					.eq("status", STATUS_AVAILABLE)
					.set("status", "CHARGING")
					.set("status_updated_at", now));
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "车辆状态已变化，请刷新后重试");
		}
		this.operationLogService.record(BIZ_TYPE, id, "CHARGING_START", STATUS_AVAILABLE, "CHARGING", operatorId,
				"登记开始充电");
		BizVehicle refreshed = this.vehicleMapper.selectById(id);
		return toLiveVO(refreshed == null ? vehicle : refreshed);
	}

	@Transactional
	public VehicleLiveVO endCharging(Long id, VehicleChargingRequest request, Long operatorId) {
		BizVehicle vehicle = lockVehicle(id);
		if (vehicle == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		if (!"CHARGING".equals(vehicle.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有充电中车辆可以登记充电完成");
		}
		Integer batteryLevel = request == null ? null : request.batteryLevel();
		LocalDateTime now = LocalDateTime.now();
		UpdateWrapper<BizVehicle> update = new UpdateWrapper<>();
		update.eq("id", id).eq("status", "CHARGING").set("status", STATUS_AVAILABLE).set("status_updated_at", now);
		if (batteryLevel != null) {
			update.set("battery_level", batteryLevel);
		}
		int updated = this.vehicleMapper.update(null, update);
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "车辆状态已变化，请刷新后重试");
		}
		this.operationLogService.record(BIZ_TYPE, id, "CHARGING_END", "CHARGING", STATUS_AVAILABLE, operatorId,
				"登记充电完成" + (batteryLevel == null ? "" : "，电量：" + batteryLevel));
		BizVehicle refreshed = this.vehicleMapper.selectById(id);
		return toLiveVO(refreshed == null ? vehicle : refreshed);
	}

	private BizVehicle lockVehicle(Long id) {
		return this.vehicleMapper.selectOne(new QueryWrapper<BizVehicle>().eq("id", id).last("FOR UPDATE"));
	}

	private void validateBatteryAvailable(Long batteryId, Long currentVehicleId) {
		if (this.batteryMapper.selectById(batteryId) == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "电池不存在");
		}
		QueryWrapper<BizVehicle> query = new QueryWrapper<BizVehicle>().eq("current_battery_id", batteryId);
		if (currentVehicleId != null) {
			query.ne("id", currentVehicleId);
		}
		Long count = this.vehicleMapper.selectCount(query);
		if (count != null && count > 0) {
			throw new BusinessException(ErrorCode.CONFLICT, "该电池已绑定其他车辆");
		}
	}

	private void validateAreaExists(Long areaId) {
		if (this.areaMapper.selectById(areaId) == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "区域不存在");
		}
	}

	private VehicleVO toVO(BizVehicle vehicle) {
		return new VehicleVO(vehicle.getId(), vehicle.getVehicleNo(), vehicle.getStatus(), vehicle.getBatteryLevel(),
				vehicle.getCurrentBatteryId(), vehicle.getCurrentAreaId(), vehicle.getLongitude(),
				vehicle.getLatitude(), vehicle.getLocationUpdatedAt(), vehicle.getDataSource(), vehicle.getFaultFlag(),
				vehicle.getFaultCode());
	}

	private VehicleLiveVO toLiveVO(BizVehicle vehicle) {
		return new VehicleLiveVO(vehicle.getId(), vehicle.getVehicleNo(), vehicle.getStatus(),
				vehicle.getBatteryLevel(), vehicle.getLongitude(), vehicle.getLatitude(),
				vehicle.getLocationUpdatedAt(), vehicle.getDataSource(), vehicle.getFaultFlag(),
				vehicle.getCurrentAreaId(), isStale(vehicle.getLocationUpdatedAt()));
	}

	private boolean isStale(LocalDateTime locationUpdatedAt) {
		if (locationUpdatedAt == null) {
			return true;
		}
		return locationUpdatedAt.isBefore(LocalDateTime.now().minusSeconds(this.staleAfterSeconds));
	}

}
