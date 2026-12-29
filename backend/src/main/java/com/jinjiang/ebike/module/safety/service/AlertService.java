package com.jinjiang.ebike.module.safety.service;

import java.time.LocalDateTime;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;
import com.jinjiang.ebike.module.safety.dto.AlertCreateRequest;
import com.jinjiang.ebike.module.safety.dto.AlertVO;
import com.jinjiang.ebike.module.safety.entity.BizAlert;
import com.jinjiang.ebike.module.safety.mapper.BizAlertMapper;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

/**
 * F-10 alert query, manual charging anomaly registration and handling.
 */
@Service
public class AlertService {

	private static final String BIZ_TYPE = "ALERT";

	private static final String STATUS_OPEN = "OPEN";

	private static final List<String> HANDLE_TARGETS = List.of("CONFIRMED", "HANDLED", "DISMISSED");

	private final BizAlertMapper alertMapper;

	private final BizVehicleMapper vehicleMapper;

	private final BizAreaMapper areaMapper;

	private final OperationLogService operationLogService;

	public AlertService(BizAlertMapper alertMapper, BizVehicleMapper vehicleMapper, BizAreaMapper areaMapper,
			OperationLogService operationLogService) {
		this.alertMapper = alertMapper;
		this.vehicleMapper = vehicleMapper;
		this.areaMapper = areaMapper;
		this.operationLogService = operationLogService;
	}

	@Transactional
	public AlertVO createManual(Long operatorId, AlertCreateRequest request) {
		String alertType = request.alertType() == null ? "" : request.alertType().trim().toUpperCase();
		if (!"CHARGING_ANOMALY".equals(alertType)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "手工登记当前仅支持 CHARGING_ANOMALY");
		}
		if (this.vehicleMapper.selectById(request.vehicleId()) == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		if (request.areaId() != null && this.areaMapper.selectById(request.areaId()) == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "区域不存在");
		}
		String description = request.description() == null ? "" : request.description().trim();
		if (description.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "告警描述不能为空");
		}
		BizAlert alert = new BizAlert();
		alert.setAlertType(alertType);
		alert.setVehicleId(request.vehicleId());
		alert.setAreaId(request.areaId());
		alert.setLongitude(request.longitude());
		alert.setLatitude(request.latitude());
		alert.setDetectedAt(LocalDateTime.now());
		alert.setDescription(description);
		alert.setStatus(STATUS_OPEN);
		this.alertMapper.insert(alert);
		this.operationLogService.record(BIZ_TYPE, alert.getId(), "CREATE", null, STATUS_OPEN, operatorId, description);
		return toVO(alert);
	}

	public PageResult<AlertVO> list(PageQuery page, String alertType, String status, Long vehicleId, Long areaId,
			LocalDateTime startTime, LocalDateTime endTime) {
		QueryWrapper<BizAlert> query = new QueryWrapper<>();
		String normalizedType = alertType == null ? "" : alertType.trim().toUpperCase();
		if (!normalizedType.isEmpty()) {
			query.eq("alert_type", normalizedType);
		}
		String normalizedStatus = status == null ? "" : status.trim().toUpperCase();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		if (vehicleId != null) {
			query.eq("vehicle_id", vehicleId);
		}
		if (areaId != null) {
			query.eq("area_id", areaId);
		}
		if (startTime != null) {
			query.ge("detected_at", startTime);
		}
		if (endTime != null) {
			query.le("detected_at", endTime);
		}
		long total = this.alertMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		return PageResult.of(this.alertMapper.selectList(query).stream().map(this::toVO).toList(), total, page);
	}

	public AlertVO detail(Long id) {
		return toVO(requireAlert(id));
	}

	@Transactional
	public AlertVO handle(Long id, String status, String handleResult, Long operatorId) {
		BizAlert alert = requireAlertForUpdate(id);
		String target = status == null ? "" : status.trim().toUpperCase();
		if (!HANDLE_TARGETS.contains(target)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "处理状态只能为 CONFIRMED、HANDLED 或 DISMISSED");
		}
		if (!STATUS_OPEN.equals(alert.getStatus()) && !"CONFIRMED".equals(alert.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "当前告警状态不允许处理");
		}
		if ("CONFIRMED".equals(target) && !STATUS_OPEN.equals(alert.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有待处理告警可以确认");
		}
		LocalDateTime now = LocalDateTime.now();
		int updated = this.alertMapper.update(null,
				new UpdateWrapper<BizAlert>().eq("id", id)
					.eq("status", alert.getStatus())
					.set("status", target)
					.set("handled_by", operatorId)
					.set("handled_at", now)
					.set("handle_result", handleResult));
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "告警状态已变化，请刷新后重试");
		}
		this.operationLogService.record(BIZ_TYPE, id, "HANDLE", alert.getStatus(), target, operatorId, handleResult);
		alert.setStatus(target);
		alert.setHandledBy(operatorId);
		alert.setHandledAt(now);
		alert.setHandleResult(handleResult);
		return toVO(alert);
	}

	private BizAlert requireAlert(Long id) {
		BizAlert alert = this.alertMapper.selectById(id);
		if (alert == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "告警不存在");
		}
		return alert;
	}

	private BizAlert requireAlertForUpdate(Long id) {
		BizAlert alert = this.alertMapper.selectOne(new QueryWrapper<BizAlert>().eq("id", id).last("FOR UPDATE"));
		if (alert == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "告警不存在");
		}
		return alert;
	}

	private AlertVO toVO(BizAlert alert) {
		return new AlertVO(alert.getId(), alert.getAlertType(), alert.getVehicleId(), alert.getAreaId(),
				alert.getRentalId(), alert.getLongitude(), alert.getLatitude(), alert.getDetectedAt(),
				alert.getDescription(), alert.getStatus(), alert.getHandledBy(), alert.getHandledAt(),
				alert.getHandleResult());
	}

}
