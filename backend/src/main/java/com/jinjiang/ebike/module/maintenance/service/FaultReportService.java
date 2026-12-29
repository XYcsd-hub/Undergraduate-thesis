package com.jinjiang.ebike.module.maintenance.service;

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
import com.jinjiang.ebike.module.maintenance.dto.FaultReportCreateRequest;
import com.jinjiang.ebike.module.maintenance.dto.FaultReportVO;
import com.jinjiang.ebike.module.maintenance.entity.BizFaultReport;
import com.jinjiang.ebike.module.maintenance.entity.BizWorkOrder;
import com.jinjiang.ebike.module.maintenance.mapper.BizFaultReportMapper;
import com.jinjiang.ebike.module.maintenance.mapper.BizWorkOrderMapper;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

/**
 * F-05 fault reports. Q-11 (ADR-012): a valid report marks an available vehicle as FAULT
 * and opens a PENDING work order unless the vehicle already has an open work order.
 */
@Service
public class FaultReportService {

	private static final List<String> OPEN_WORK_ORDER_STATUSES = List.of("PENDING", "ASSIGNED", "REPAIRING",
			"PENDING_VERIFY");

	private final BizFaultReportMapper faultReportMapper;

	private final BizWorkOrderMapper workOrderMapper;

	private final BizVehicleMapper vehicleMapper;

	private final WorkOrderService workOrderService;

	private final OperationLogService operationLogService;

	public FaultReportService(BizFaultReportMapper faultReportMapper, BizWorkOrderMapper workOrderMapper,
			BizVehicleMapper vehicleMapper, WorkOrderService workOrderService,
			OperationLogService operationLogService) {
		this.faultReportMapper = faultReportMapper;
		this.workOrderMapper = workOrderMapper;
		this.vehicleMapper = vehicleMapper;
		this.workOrderService = workOrderService;
		this.operationLogService = operationLogService;
	}

	@Transactional
	public FaultReportVO create(Long userId, FaultReportCreateRequest request) {
		BizVehicle vehicle = this.vehicleMapper
			.selectOne(new QueryWrapper<BizVehicle>().eq("id", request.vehicleId()).last("FOR UPDATE"));
		if (vehicle == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		String faultType = request.faultType() == null ? "" : request.faultType().trim();
		String description = request.description() == null ? "" : request.description().trim();
		if (faultType.isBlank() || description.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "故障类型和描述不能为空");
		}
		BizFaultReport report = new BizFaultReport();
		report.setReporterId(userId);
		report.setVehicleId(request.vehicleId());
		report.setFaultType(faultType);
		report.setDescription(description);
		report.setLongitude(request.longitude());
		report.setLatitude(request.latitude());
		report.setPhotoFileId(request.photoFileId());
		report.setReportedAt(LocalDateTime.now());
		report.setStatus("SUBMITTED");
		this.faultReportMapper.insert(report);
		LocalDateTime now = LocalDateTime.now();
		UpdateWrapper<BizVehicle> vehicleUpdate = new UpdateWrapper<>();
		vehicleUpdate.eq("id", request.vehicleId()).set("fault_flag", 1).set("status_updated_at", now);
		if ("AVAILABLE".equals(vehicle.getStatus())) {
			vehicleUpdate.set("status", "FAULT");
		}
		this.vehicleMapper.update(null, vehicleUpdate);
		this.operationLogService.record("FAULT_REPORT", report.getId(), "CREATE", null, "SUBMITTED", userId,
				"提交故障上报：" + faultType);
		BizWorkOrder openOrder = this.workOrderMapper
			.selectOne(new QueryWrapper<BizWorkOrder>().eq("vehicle_id", request.vehicleId())
				.in("status", OPEN_WORK_ORDER_STATUSES)
				.orderByDesc("id")
				.last("LIMIT 1 FOR UPDATE"));
		if (openOrder != null) {
			report.setStatus("IN_WORK_ORDER");
			this.faultReportMapper.update(null,
					new UpdateWrapper<BizFaultReport>().eq("id", report.getId()).set("status", "IN_WORK_ORDER"));
			this.operationLogService.record("WORK_ORDER", openOrder.getId(), "APPEND_REPORT", openOrder.getStatus(),
					openOrder.getStatus(), userId, "追加故障上报 #" + report.getId() + "：" + description);
		}
		else {
			this.workOrderService.createFromSource(request.vehicleId(), "FAULT_REPORT", report.getId(), description,
					userId);
			report.setStatus("IN_WORK_ORDER");
		}
		return toVO(report);
	}

	public PageResult<FaultReportVO> list(Long userId, boolean canReadAll, PageQuery page, String status,
			Long vehicleId, LocalDateTime startTime, LocalDateTime endTime) {
		QueryWrapper<BizFaultReport> query = new QueryWrapper<>();
		if (!canReadAll) {
			query.eq("reporter_id", userId);
		}
		String normalizedStatus = status == null ? "" : status.trim();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		if (vehicleId != null) {
			query.eq("vehicle_id", vehicleId);
		}
		if (startTime != null) {
			query.ge("reported_at", startTime);
		}
		if (endTime != null) {
			query.le("reported_at", endTime);
		}
		long total = this.faultReportMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<FaultReportVO> list = this.faultReportMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	private FaultReportVO toVO(BizFaultReport report) {
		return new FaultReportVO(report.getId(), report.getReporterId(), report.getVehicleId(), report.getFaultType(),
				report.getDescription(), report.getLongitude(), report.getLatitude(), report.getPhotoFileId(),
				report.getReportedAt(), report.getStatus());
	}

}
