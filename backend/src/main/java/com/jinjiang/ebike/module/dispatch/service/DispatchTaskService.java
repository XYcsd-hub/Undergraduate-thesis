package com.jinjiang.ebike.module.dispatch.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
import com.jinjiang.ebike.module.dispatch.dto.DispatchTaskVO;
import com.jinjiang.ebike.module.dispatch.entity.BizDispatchPlan;
import com.jinjiang.ebike.module.dispatch.entity.BizDispatchPlanItem;
import com.jinjiang.ebike.module.dispatch.entity.BizDispatchTask;
import com.jinjiang.ebike.module.dispatch.mapper.BizDispatchPlanItemMapper;
import com.jinjiang.ebike.module.dispatch.mapper.BizDispatchPlanMapper;
import com.jinjiang.ebike.module.dispatch.mapper.BizDispatchTaskMapper;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

/**
 * F-13 dispatch task execution (ADR-013): tasks are created from a CONFIRMED plan,
 * assigned, started, then completed (vehicle moved to destination and inventory derived
 * from current_area_id) or failed (inventory unchanged).
 */
@Service
public class DispatchTaskService {

	public static final String STATUS_PENDING = "PENDING";

	public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";

	public static final String STATUS_COMPLETED = "COMPLETED";

	public static final String STATUS_FAILED = "FAILED";

	private static final String BIZ_TYPE = "DISPATCH_TASK";

	private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

	private final BizDispatchPlanMapper planMapper;

	private final BizDispatchPlanItemMapper itemMapper;

	private final BizDispatchTaskMapper taskMapper;

	private final BizVehicleMapper vehicleMapper;

	private final SysUserMapper userMapper;

	private final OperationLogService operationLogService;

	public DispatchTaskService(BizDispatchPlanMapper planMapper, BizDispatchPlanItemMapper itemMapper,
			BizDispatchTaskMapper taskMapper, BizVehicleMapper vehicleMapper, SysUserMapper userMapper,
			OperationLogService operationLogService) {
		this.planMapper = planMapper;
		this.itemMapper = itemMapper;
		this.taskMapper = taskMapper;
		this.vehicleMapper = vehicleMapper;
		this.userMapper = userMapper;
		this.operationLogService = operationLogService;
	}

	@Transactional
	public List<DispatchTaskVO> createFromPlan(Long planId, Long operatorId) {
		BizDispatchPlan plan = this.planMapper
			.selectOne(new QueryWrapper<BizDispatchPlan>().eq("id", planId).last("FOR UPDATE"));
		if (plan == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "调度方案不存在");
		}
		if (!"CONFIRMED".equals(plan.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有已确认方案可以生成调度任务");
		}
		Long existing = this.taskMapper.selectCount(new QueryWrapper<BizDispatchTask>().eq("plan_id", planId));
		if (existing != null && existing > 0) {
			throw new BusinessException(ErrorCode.CONFLICT, "该方案已生成调度任务");
		}
		List<BizDispatchPlanItem> items = this.itemMapper
			.selectList(new QueryWrapper<BizDispatchPlanItem>().eq("plan_id", planId)
				.orderByAsc("sort_order")
				.orderByAsc("id"));
		if (items.isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "调度方案没有可执行明细");
		}
		List<DispatchTaskVO> tasks = new ArrayList<>();
		for (BizDispatchPlanItem item : items) {
			BizDispatchTask task = new BizDispatchTask();
			task.setTaskNo(generateTaskNo());
			task.setPlanId(planId);
			task.setItemId(item.getId());
			task.setVehicleId(item.getVehicleId());
			task.setFromAreaId(item.getFromAreaId());
			task.setToAreaId(item.getToAreaId());
			task.setStatus(STATUS_PENDING);
			task.setCreatedBy(operatorId);
			this.taskMapper.insert(task);
			this.operationLogService.record(BIZ_TYPE, task.getId(), "CREATE", null, STATUS_PENDING, operatorId,
					"由调度方案 " + plan.getPlanNo() + " 生成任务");
			tasks.add(toVO(task));
		}
		return tasks;
	}

	public PageResult<DispatchTaskVO> list(PageQuery page, String status, Long planId, Long vehicleId, Long assigneeId,
			LocalDateTime startTime, LocalDateTime endTime) {
		QueryWrapper<BizDispatchTask> query = new QueryWrapper<>();
		String normalizedStatus = status == null ? "" : status.trim().toUpperCase();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		if (planId != null) {
			query.eq("plan_id", planId);
		}
		if (vehicleId != null) {
			query.eq("vehicle_id", vehicleId);
		}
		if (assigneeId != null) {
			query.eq("assignee_id", assigneeId);
		}
		if (startTime != null) {
			query.ge("created_at", startTime);
		}
		if (endTime != null) {
			query.le("created_at", endTime);
		}
		long total = this.taskMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<DispatchTaskVO> list = this.taskMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	public DispatchTaskVO detail(Long id) {
		return toVO(requireTask(id));
	}

	@Transactional
	public DispatchTaskVO assign(Long id, Long assigneeId, Long operatorId) {
		BizDispatchTask task = requireTaskForUpdate(id);
		if (!STATUS_PENDING.equals(task.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有待执行任务可以指派");
		}
		SysUser assignee = this.userMapper.selectById(assigneeId);
		if (assignee == null || !Integer.valueOf(1).equals(assignee.getStatus())) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "执行人不存在或已停用");
		}
		int updated = this.taskMapper.update(null,
				new UpdateWrapper<BizDispatchTask>().eq("id", id)
					.eq("status", STATUS_PENDING)
					.set("assignee_id", assigneeId));
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "任务状态已变化，请刷新后重试");
		}
		this.operationLogService.record(BIZ_TYPE, id, "ASSIGN", STATUS_PENDING, STATUS_PENDING, operatorId,
				"指派执行人：" + assigneeId);
		task.setAssigneeId(assigneeId);
		return toVO(task);
	}

	@Transactional
	public DispatchTaskVO start(Long id, Long operatorId) {
		BizDispatchTask task = requireTaskForUpdate(id);
		if (!STATUS_PENDING.equals(task.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有待执行任务可以开始执行");
		}
		LocalDateTime now = LocalDateTime.now();
		UpdateWrapper<BizDispatchTask> update = new UpdateWrapper<>();
		update.eq("id", id).eq("status", STATUS_PENDING).set("status", STATUS_IN_PROGRESS).set("started_at", now);
		if (task.getAssigneeId() == null) {
			update.set("assignee_id", operatorId);
		}
		int updated = this.taskMapper.update(null, update);
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "任务状态已变化，请刷新后重试");
		}
		this.operationLogService.record(BIZ_TYPE, id, "START", STATUS_PENDING, STATUS_IN_PROGRESS, operatorId,
				"开始执行调度任务");
		task.setStatus(STATUS_IN_PROGRESS);
		task.setStartedAt(now);
		if (task.getAssigneeId() == null) {
			task.setAssigneeId(operatorId);
		}
		return toVO(task);
	}

	@Transactional
	public DispatchTaskVO complete(Long id, String resultRemark, Long operatorId) {
		BizDispatchTask task = requireTaskForUpdate(id);
		if (!STATUS_IN_PROGRESS.equals(task.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有执行中任务可以完成");
		}
		BizVehicle vehicle = this.vehicleMapper
			.selectOne(new QueryWrapper<BizVehicle>().eq("id", task.getVehicleId()).last("FOR UPDATE"));
		if (vehicle == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "任务车辆不存在");
		}
		if (!"AVAILABLE".equals(vehicle.getStatus()) || !task.getFromAreaId().equals(vehicle.getCurrentAreaId())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "车辆不在调出站点或当前不可执行调度");
		}
		LocalDateTime now = LocalDateTime.now();
		int updated = this.taskMapper.update(null,
				new UpdateWrapper<BizDispatchTask>().eq("id", id)
					.eq("status", STATUS_IN_PROGRESS)
					.set("status", STATUS_COMPLETED)
					.set("finished_at", now)
					.set("result_remark", resultRemark));
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "任务状态已变化，请刷新后重试");
		}
		this.vehicleMapper.update(null,
				new UpdateWrapper<BizVehicle>().eq("id", task.getVehicleId())
					.eq("current_area_id", task.getFromAreaId())
					.set("current_area_id", task.getToAreaId())
					.set("status_updated_at", now));
		this.operationLogService.record(BIZ_TYPE, id, "COMPLETE", STATUS_IN_PROGRESS, STATUS_COMPLETED, operatorId,
				resultRemark == null || resultRemark.isBlank() ? "调度完成，车辆已移至调入站点" : resultRemark);
		task.setStatus(STATUS_COMPLETED);
		task.setFinishedAt(now);
		task.setResultRemark(resultRemark);
		return toVO(task);
	}

	@Transactional
	public DispatchTaskVO fail(Long id, String resultRemark, Long operatorId) {
		BizDispatchTask task = requireTaskForUpdate(id);
		if (!STATUS_IN_PROGRESS.equals(task.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有执行中任务可以标记失败");
		}
		if (resultRemark == null || resultRemark.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "失败原因不能为空");
		}
		LocalDateTime now = LocalDateTime.now();
		int updated = this.taskMapper.update(null,
				new UpdateWrapper<BizDispatchTask>().eq("id", id)
					.eq("status", STATUS_IN_PROGRESS)
					.set("status", STATUS_FAILED)
					.set("finished_at", now)
					.set("result_remark", resultRemark.trim()));
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "任务状态已变化，请刷新后重试");
		}
		this.operationLogService.record(BIZ_TYPE, id, "FAIL", STATUS_IN_PROGRESS, STATUS_FAILED, operatorId,
				resultRemark.trim());
		task.setStatus(STATUS_FAILED);
		task.setFinishedAt(now);
		task.setResultRemark(resultRemark.trim());
		return toVO(task);
	}

	private BizDispatchTask requireTask(Long id) {
		BizDispatchTask task = this.taskMapper.selectById(id);
		if (task == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "调度任务不存在");
		}
		return task;
	}

	private BizDispatchTask requireTaskForUpdate(Long id) {
		BizDispatchTask task = this.taskMapper
			.selectOne(new QueryWrapper<BizDispatchTask>().eq("id", id).last("FOR UPDATE"));
		if (task == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "调度任务不存在");
		}
		return task;
	}

	private String generateTaskNo() {
		return "DT" + NO_FORMATTER.format(LocalDateTime.now()) + ThreadLocalRandom.current().nextInt(1000, 10000);
	}

	private DispatchTaskVO toVO(BizDispatchTask task) {
		return new DispatchTaskVO(task.getId(), task.getTaskNo(), task.getPlanId(), task.getItemId(),
				task.getVehicleId(), task.getFromAreaId(), task.getToAreaId(), task.getAssigneeId(), task.getStatus(),
				task.getCreatedBy(), task.getStartedAt(), task.getFinishedAt(), task.getResultRemark(),
				task.getCreatedAt());
	}

}
