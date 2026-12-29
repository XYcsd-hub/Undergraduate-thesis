package com.jinjiang.ebike.module.maintenance.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.auth.entity.SysUser;
import com.jinjiang.ebike.module.auth.mapper.SysUserMapper;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderAssignRequest;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderCreateRequest;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderDetailVO;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderLogVO;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderTransitionRequest;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderVO;
import com.jinjiang.ebike.module.maintenance.entity.BizFaultReport;
import com.jinjiang.ebike.module.maintenance.entity.BizInspection;
import com.jinjiang.ebike.module.maintenance.entity.BizOperationLog;
import com.jinjiang.ebike.module.maintenance.entity.BizWorkOrder;
import com.jinjiang.ebike.module.maintenance.mapper.BizFaultReportMapper;
import com.jinjiang.ebike.module.maintenance.mapper.BizInspectionMapper;
import com.jinjiang.ebike.module.maintenance.mapper.BizWorkOrderMapper;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

/**
 * F-07 repair work orders and their status history.
 *
 * <p>
 * Transition semantics are the provisional rules from Q-11: ASSIGN/ACCEPT -> ASSIGNED,
 * START -> REPAIRING, COMPLETE -> PENDING_VERIFY, VERIFY -> COMPLETED, CLOSE records
 * closure on COMPLETED.
 */
@Service
public class WorkOrderService {

	public static final String STATUS_PENDING = "PENDING";

	public static final String STATUS_ASSIGNED = "ASSIGNED";

	public static final String STATUS_REPAIRING = "REPAIRING";

	public static final String STATUS_PENDING_VERIFY = "PENDING_VERIFY";

	public static final String STATUS_COMPLETED = "COMPLETED";

	public static final String BIZ_TYPE = "WORK_ORDER";

	private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

	private final BizWorkOrderMapper workOrderMapper;

	private final BizFaultReportMapper faultReportMapper;

	private final BizInspectionMapper inspectionMapper;

	private final BizVehicleMapper vehicleMapper;

	private final SysUserMapper userMapper;

	private final OperationLogService operationLogService;

	public WorkOrderService(BizWorkOrderMapper workOrderMapper, BizFaultReportMapper faultReportMapper,
			BizInspectionMapper inspectionMapper, BizVehicleMapper vehicleMapper, SysUserMapper userMapper,
			OperationLogService operationLogService) {
		this.workOrderMapper = workOrderMapper;
		this.faultReportMapper = faultReportMapper;
		this.inspectionMapper = inspectionMapper;
		this.vehicleMapper = vehicleMapper;
		this.userMapper = userMapper;
		this.operationLogService = operationLogService;
	}

	@Transactional
	public WorkOrderVO create(Long creatorId, WorkOrderCreateRequest request) {
		if (request.vehicleId() == null || this.vehicleMapper.selectById(request.vehicleId()) == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "车辆不存在");
		}
		String sourceType = request.sourceType() == null ? "" : request.sourceType().trim().toUpperCase();
		if (!List.of("FAULT_REPORT", "INSPECTION", "MANUAL").contains(sourceType)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的工单来源类型");
		}
		Long sourceId = request.sourceId();
		if ("FAULT_REPORT".equals(sourceType)) {
			if (sourceId == null) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "故障工单缺少来源记录");
			}
			BizFaultReport report = this.faultReportMapper.selectById(sourceId);
			if (report == null || !request.vehicleId().equals(report.getVehicleId())) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "故障上报记录不存在或车辆不匹配");
			}
		}
		else if ("INSPECTION".equals(sourceType)) {
			if (sourceId == null) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "巡检工单缺少来源记录");
			}
			BizInspection inspection = this.inspectionMapper.selectById(sourceId);
			if (inspection == null || !request.vehicleId().equals(inspection.getVehicleId())) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "巡检记录不存在或车辆不匹配");
			}
		}
		else {
			sourceId = null;
		}
		String description = request.description() == null ? "" : request.description().trim();
		if (description.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "工单描述不能为空");
		}
		return createFromSource(request.vehicleId(), sourceType, sourceId, description, creatorId);
	}

	@Transactional
	public WorkOrderVO createFromSource(Long vehicleId, String sourceType, Long sourceId, String description,
			Long creatorId) {
		BizWorkOrder workOrder = new BizWorkOrder();
		workOrder.setWorkOrderNo(generateWorkOrderNo());
		workOrder.setVehicleId(vehicleId);
		workOrder.setSourceType(sourceType);
		workOrder.setSourceId(sourceId);
		workOrder.setDescription(description);
		workOrder.setStatus(STATUS_PENDING);
		workOrder.setCreatorId(creatorId);
		this.workOrderMapper.insert(workOrder);
		this.operationLogService.record(BIZ_TYPE, workOrder.getId(), "CREATE", null, STATUS_PENDING, creatorId, "创建工单");
		if ("FAULT_REPORT".equals(sourceType) && sourceId != null) {
			this.faultReportMapper.update(null,
					new UpdateWrapper<BizFaultReport>().eq("id", sourceId).set("status", "IN_WORK_ORDER"));
		}
		return toVO(workOrder);
	}

	public PageResult<WorkOrderVO> list(PageQuery page, String status, Long vehicleId, Long assigneeId,
			String sourceType, LocalDateTime startTime, LocalDateTime endTime) {
		QueryWrapper<BizWorkOrder> query = new QueryWrapper<>();
		String normalizedStatus = status == null ? "" : status.trim();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		if (vehicleId != null) {
			query.eq("vehicle_id", vehicleId);
		}
		if (assigneeId != null) {
			query.eq("assignee_id", assigneeId);
		}
		String normalizedSource = sourceType == null ? "" : sourceType.trim().toUpperCase();
		if (!normalizedSource.isEmpty()) {
			query.eq("source_type", normalizedSource);
		}
		if (startTime != null) {
			query.ge("created_at", startTime);
		}
		if (endTime != null) {
			query.le("created_at", endTime);
		}
		long total = this.workOrderMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		return PageResult.of(this.workOrderMapper.selectList(query).stream().map(this::toVO).toList(), total, page);
	}

	public WorkOrderDetailVO detail(Long id) {
		BizWorkOrder workOrder = this.workOrderMapper.selectById(id);
		if (workOrder == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "工单不存在");
		}
		List<WorkOrderLogVO> logs = this.operationLogService.list(BIZ_TYPE, id).stream().map(this::toLogVO).toList();
		return new WorkOrderDetailVO(toVO(workOrder), logs);
	}

	@Transactional
	public WorkOrderVO assign(Long id, WorkOrderAssignRequest request, Long operatorId) {
		BizWorkOrder workOrder = requireWorkOrderForUpdate(id);
		if (!STATUS_PENDING.equals(workOrder.getStatus()) && !STATUS_ASSIGNED.equals(workOrder.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "当前工单状态不允许指派");
		}
		SysUser assignee = this.userMapper.selectById(request.assigneeId());
		if (assignee == null || !Integer.valueOf(1).equals(assignee.getStatus())) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "处理人不存在或已停用");
		}
		LocalDateTime now = LocalDateTime.now();
		int updated = this.workOrderMapper.update(null,
				new UpdateWrapper<BizWorkOrder>().eq("id", id)
					.eq("status", workOrder.getStatus())
					.set("assignee_id", request.assigneeId())
					.set("status", STATUS_ASSIGNED)
					.set("accepted_at", now));
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "当前工单状态不允许指派");
		}
		this.operationLogService.record(BIZ_TYPE, id, "ASSIGN", workOrder.getStatus(), STATUS_ASSIGNED, operatorId,
				"指派处理人：" + request.assigneeId());
		workOrder.setAssigneeId(request.assigneeId());
		workOrder.setStatus(STATUS_ASSIGNED);
		workOrder.setAcceptedAt(now);
		return toVO(workOrder);
	}

	@Transactional
	public WorkOrderVO transition(Long id, WorkOrderTransitionRequest request, Long operatorId) {
		BizWorkOrder workOrder = requireWorkOrderForUpdate(id);
		String action = request.action() == null ? "" : request.action().trim().toUpperCase();
		String fromStatus = workOrder.getStatus();
		String toStatus = fromStatus;
		UpdateWrapper<BizWorkOrder> update = new UpdateWrapper<>();
		update.eq("id", id).eq("status", fromStatus);
		LocalDateTime now = LocalDateTime.now();
		String remark = request.remark();
		switch (action) {
			case "ACCEPT" -> {
				if (!STATUS_PENDING.equals(fromStatus) && !STATUS_ASSIGNED.equals(fromStatus)) {
					throw new BusinessException(ErrorCode.INVALID_STATE, "当前状态不允许受理");
				}
				toStatus = STATUS_ASSIGNED;
				update.set("status", toStatus).set("accepted_at", now);
				if (workOrder.getAssigneeId() == null) {
					update.set("assignee_id", operatorId);
				}
			}
			case "START" -> {
				if (!STATUS_ASSIGNED.equals(fromStatus)) {
					throw new BusinessException(ErrorCode.INVALID_STATE, "只有已指派工单可以开始维修");
				}
				toStatus = STATUS_REPAIRING;
				update.set("status", toStatus).set("started_at", now);
				markVehicleMaintenance(workOrder.getVehicleId(), now);
			}
			case "COMPLETE" -> {
				if (!STATUS_REPAIRING.equals(fromStatus)) {
					throw new BusinessException(ErrorCode.INVALID_STATE, "只有维修中工单可以完成");
				}
				String repairResult = request.repairResult() == null ? "" : request.repairResult().trim();
				if (repairResult.isBlank()) {
					throw new BusinessException(ErrorCode.VALIDATION_ERROR, "完成维修必须填写维修结果");
				}
				toStatus = STATUS_PENDING_VERIFY;
				update.set("status", toStatus).set("repair_result", repairResult).set("completed_at", now);
				remark = repairResult;
			}
			case "VERIFY" -> {
				if (!STATUS_PENDING_VERIFY.equals(fromStatus)) {
					throw new BusinessException(ErrorCode.INVALID_STATE, "只有待验收工单可以验收");
				}
				if (workOrder.getAssigneeId() != null && workOrder.getAssigneeId().equals(operatorId)) {
					throw new BusinessException(ErrorCode.FORBIDDEN, "维修人不能验收本人处理的工单");
				}
				String verifyResult = request.verifyResult() == null || request.verifyResult().isBlank() ? "PASS"
						: request.verifyResult().trim().toUpperCase();
				if (!List.of("PASS", "FAIL", "SCRAP").contains(verifyResult)) {
					throw new BusinessException(ErrorCode.VALIDATION_ERROR, "验收结论只能为 PASS、FAIL 或 SCRAP");
				}
				update.set("verified_by", operatorId).set("verified_at", now).set("verify_result", verifyResult);
				if ("FAIL".equals(verifyResult)) {
					toStatus = STATUS_REPAIRING;
					update.set("status", toStatus).set("completed_at", null).set("repair_result", null);
					remark = remark == null || remark.isBlank() ? "验收不通过，退回维修" : "验收不通过，退回维修：" + remark;
				}
				else {
					toStatus = STATUS_COMPLETED;
					update.set("status", toStatus);
					if ("SCRAP".equals(verifyResult)) {
						scrapVehicle(workOrder.getVehicleId(), now);
						remark = remark == null || remark.isBlank() ? "无法维修，车辆转停用" : "无法维修，车辆转停用：" + remark;
					}
					else {
						restoreVehicleAfterRepair(workOrder.getVehicleId(), now);
					}
					if ("FAULT_REPORT".equals(workOrder.getSourceType()) && workOrder.getSourceId() != null) {
						this.faultReportMapper.update(null,
								new UpdateWrapper<BizFaultReport>().eq("id", workOrder.getSourceId())
									.set("status", "CLOSED"));
					}
				}
			}
			case "CLOSE" -> {
				if (!STATUS_COMPLETED.equals(fromStatus)) {
					throw new BusinessException(ErrorCode.INVALID_STATE, "只有已完成工单可以关闭");
				}
				toStatus = STATUS_COMPLETED;
			}
			default -> throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的工单动作");
		}
		int updated = this.workOrderMapper.update(null, update);
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "工单状态已变化，请刷新后重试");
		}
		this.operationLogService.record(BIZ_TYPE, id, action, fromStatus, toStatus, operatorId, remark);
		BizWorkOrder updatedOrder = this.workOrderMapper.selectById(id);
		return toVO(updatedOrder == null ? workOrder : updatedOrder);
	}

	private BizWorkOrder requireWorkOrder(Long id) {
		BizWorkOrder workOrder = this.workOrderMapper.selectById(id);
		if (workOrder == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "工单不存在");
		}
		return workOrder;
	}

	private BizWorkOrder requireWorkOrderForUpdate(Long id) {
		BizWorkOrder workOrder = this.workOrderMapper
			.selectOne(new QueryWrapper<BizWorkOrder>().eq("id", id).last("FOR UPDATE"));
		if (workOrder == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "工单不存在");
		}
		return workOrder;
	}

	private void markVehicleMaintenance(Long vehicleId, LocalDateTime now) {
		BizVehicle vehicle = this.vehicleMapper.selectById(vehicleId);
		if (vehicle == null) {
			return;
		}
		UpdateWrapper<BizVehicle> update = new UpdateWrapper<>();
		update.eq("id", vehicleId).set("fault_flag", 1).set("status_updated_at", now);
		if (List.of("FAULT", "AVAILABLE", "MAINTENANCE").contains(vehicle.getStatus())) {
			update.set("status", "MAINTENANCE");
		}
		this.vehicleMapper.update(null, update);
	}

	private void scrapVehicle(Long vehicleId, LocalDateTime now) {
		BizVehicle vehicle = this.vehicleMapper.selectById(vehicleId);
		if (vehicle == null) {
			return;
		}
		this.vehicleMapper.update(null,
				new UpdateWrapper<BizVehicle>().eq("id", vehicleId)
					.set("status", "DISABLED")
					.set("fault_flag", 0)
					.set("status_updated_at", now));
	}

	private void restoreVehicleAfterRepair(Long vehicleId, LocalDateTime now) {
		BizVehicle vehicle = this.vehicleMapper.selectById(vehicleId);
		if (vehicle == null) {
			return;
		}
		UpdateWrapper<BizVehicle> update = new UpdateWrapper<>();
		update.eq("id", vehicleId).set("fault_flag", 0).set("status_updated_at", now);
		if ("FAULT".equals(vehicle.getStatus()) || "MAINTENANCE".equals(vehicle.getStatus())) {
			update.set("status", "AVAILABLE");
		}
		this.vehicleMapper.update(null, update);
	}

	private String generateWorkOrderNo() {
		return "WO" + NO_FORMATTER.format(LocalDateTime.now()) + ThreadLocalRandom.current().nextInt(1000, 10000);
	}

	private WorkOrderVO toVO(BizWorkOrder order) {
		return new WorkOrderVO(order.getId(), order.getWorkOrderNo(), order.getVehicleId(), order.getSourceType(),
				order.getSourceId(), order.getDescription(), order.getStatus(), order.getAssigneeId(),
				order.getCreatorId(), order.getAcceptedAt(), order.getStartedAt(), order.getCompletedAt(),
				order.getRepairResult(), order.getVerifiedBy(), order.getVerifiedAt(), order.getVerifyResult());
	}

	private WorkOrderLogVO toLogVO(BizOperationLog log) {
		return new WorkOrderLogVO(log.getAction(), log.getFromStatus(), log.getToStatus(), log.getOperatorId(),
				log.getRemark(), log.getCreatedAt());
	}

}
