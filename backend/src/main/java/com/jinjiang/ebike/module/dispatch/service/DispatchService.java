package com.jinjiang.ebike.module.dispatch.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.area.entity.BizArea;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.dispatch.dto.DispatchGenerateRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanGenerateVO;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanItemRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanItemVO;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanUpdateRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanVO;
import com.jinjiang.ebike.module.dispatch.dto.DispatchRuleOverrides;
import com.jinjiang.ebike.module.dispatch.dto.StationInventoryVO;
import com.jinjiang.ebike.module.dispatch.entity.BizDispatchPlan;
import com.jinjiang.ebike.module.dispatch.entity.BizDispatchPlanItem;
import com.jinjiang.ebike.module.dispatch.mapper.BizDispatchPlanItemMapper;
import com.jinjiang.ebike.module.dispatch.mapper.BizDispatchPlanMapper;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

/**
 * F-09 station inventory and explainable rule-based dispatch suggestions (ADR-008).
 */
@Service
public class DispatchService {

	private static final String STATUS_DRAFT = "DRAFT";

	private static final String STATUS_CONFIRMED = "CONFIRMED";

	private static final String STATUS_REJECTED = "REJECTED";

	private static final String BIZ_TYPE = "DISPATCH_PLAN";

	private static final DateTimeFormatter NO_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

	private final BizDispatchPlanMapper planMapper;

	private final BizDispatchPlanItemMapper itemMapper;

	private final BizAreaMapper areaMapper;

	private final BizVehicleMapper vehicleMapper;

	private final OperationLogService operationLogService;

	private final int defaultShortageThreshold;

	private final int defaultSurplusThreshold;

	private final int defaultMinBatteryLevel;

	public DispatchService(BizDispatchPlanMapper planMapper, BizDispatchPlanItemMapper itemMapper,
			BizAreaMapper areaMapper, BizVehicleMapper vehicleMapper, OperationLogService operationLogService,
			@Value("${app.dispatch.shortage-threshold:2}") int defaultShortageThreshold,
			@Value("${app.dispatch.surplus-threshold:3}") int defaultSurplusThreshold,
			@Value("${app.dispatch.min-battery-level:30}") int defaultMinBatteryLevel) {
		this.planMapper = planMapper;
		this.itemMapper = itemMapper;
		this.areaMapper = areaMapper;
		this.vehicleMapper = vehicleMapper;
		this.operationLogService = operationLogService;
		this.defaultShortageThreshold = defaultShortageThreshold;
		this.defaultSurplusThreshold = defaultSurplusThreshold;
		this.defaultMinBatteryLevel = defaultMinBatteryLevel;
	}

	public List<StationInventoryVO> inventory() {
		List<BizArea> stations = listStations(null);
		Map<Long, List<BizVehicle>> grouped = groupVehiclesByArea();
		List<StationInventoryVO> result = new ArrayList<>();
		for (BizArea area : stations) {
			List<BizVehicle> vehicles = grouped.getOrDefault(area.getId(), List.of());
			long available = vehicles.stream().filter(this::isRentable).count();
			long reserved = vehicles.stream().filter(v -> "RESERVED".equals(v.getStatus())).count();
			long inUse = vehicles.stream().filter(v -> "IN_USE".equals(v.getStatus())).count();
			long fault = vehicles.stream().filter(v -> "FAULT".equals(v.getStatus())).count();
			long lowBattery = vehicles.stream()
				.filter(v -> v.getBatteryLevel() != null && v.getBatteryLevel() < this.defaultMinBatteryLevel)
				.count();
			result.add(new StationInventoryVO(area.getId(), area.getName(), area.getCapacity(), vehicles.size(),
					available, reserved, inUse, fault, lowBattery));
		}
		return result;
	}

	@Transactional
	public DispatchPlanGenerateVO generate(Long operatorId, DispatchGenerateRequest request) {
		DispatchRuleOverrides overrides = request == null ? null : request.ruleOverrides();
		int shortageThreshold = overrides == null || overrides.shortageThreshold() == null
				? this.defaultShortageThreshold : overrides.shortageThreshold();
		int surplusThreshold = overrides == null || overrides.surplusThreshold() == null ? this.defaultSurplusThreshold
				: overrides.surplusThreshold();
		int minBatteryLevel = overrides == null || overrides.minBatteryLevel() == null ? this.defaultMinBatteryLevel
				: overrides.minBatteryLevel();
		validateRule(shortageThreshold, surplusThreshold, minBatteryLevel);
		List<Long> areaIds = request == null ? null : request.areaIds();
		List<BizArea> stations = listStations(areaIds);
		if (stations.isEmpty()) {
			return new DispatchPlanGenerateVO(null, "没有可用的站点");
		}
		Map<Long, List<BizVehicle>> grouped = groupVehiclesByArea();
		List<SourceState> sources = new ArrayList<>();
		List<DestinationState> destinations = new ArrayList<>();
		for (BizArea station : stations) {
			List<BizVehicle> eligible = grouped.getOrDefault(station.getId(), List.of())
				.stream()
				.filter(v -> isRentable(v) && v.getBatteryLevel() != null && v.getBatteryLevel() >= minBatteryLevel)
				.sorted(Comparator.comparing(BizVehicle::getId))
				.toList();
			int shortage = Math.max(0, shortageThreshold - eligible.size());
			int surplus = Math.max(0, eligible.size() - surplusThreshold);
			int room = station.getCapacity() == null ? Integer.MAX_VALUE
					: Math.max(0, station.getCapacity() - grouped.getOrDefault(station.getId(), List.of()).size());
			int demand = Math.min(shortage, room);
			if (demand > 0) {
				destinations.add(new DestinationState(station, demand));
			}
			if (surplus > 0) {
				sources.add(new SourceState(station, eligible, surplus));
			}
		}
		sources.sort(Comparator.comparingInt(SourceState::remaining)
			.reversed()
			.thenComparing(state -> state.area().getId()));
		destinations.sort(Comparator.comparingInt(DestinationState::remaining)
			.reversed()
			.thenComparing(state -> state.area().getId()));
		List<ItemDraft> drafts = new ArrayList<>();
		int sourceIndex = 0;
		int destIndex = 0;
		while (sourceIndex < sources.size() && destIndex < destinations.size()) {
			SourceState source = sources.get(sourceIndex);
			DestinationState destination = destinations.get(destIndex);
			if (source.area().getId().equals(destination.area().getId())) {
				destIndex++;
				continue;
			}
			int availableUnused = source.vehicles().size() - source.used();
			int count = Math.min(Math.min(source.remaining(), destination.remaining()), availableUnused);
			if (count <= 0) {
				sourceIndex++;
				continue;
			}
			for (int i = 0; i < count; i++) {
				BizVehicle vehicle = source.vehicles().get(source.used() + i);
				String reason = "调出站可用车辆 " + source.vehicles().size() + " 辆，调入站缺车 " + destination.remaining() + " 辆";
				drafts.add(new ItemDraft(source.area().getId(), destination.area().getId(), vehicle.getId(), reason));
			}
			source.take(count);
			destination.take(count);
			if (source.remaining() <= 0) {
				sourceIndex++;
			}
			if (destination.remaining() <= 0) {
				destIndex++;
			}
		}
		if (drafts.isEmpty()) {
			return new DispatchPlanGenerateVO(null, "当前站点库存未达到调度阈值，未生成方案");
		}
		LocalDateTime now = LocalDateTime.now();
		BizDispatchPlan plan = new BizDispatchPlan();
		plan.setPlanNo(generatePlanNo());
		plan.setStatus(STATUS_DRAFT);
		plan.setTriggerReason("shortageThreshold=" + shortageThreshold + ", surplusThreshold=" + surplusThreshold
				+ ", minBatteryLevel=" + minBatteryLevel + "; 生成 " + drafts.size() + " 条调度建议");
		plan.setGeneratedAt(now);
		plan.setCreatedBy(operatorId);
		this.planMapper.insert(plan);
		List<BizDispatchPlanItem> items = new ArrayList<>();
		int sortOrder = 0;
		for (ItemDraft draft : drafts) {
			BizDispatchPlanItem item = new BizDispatchPlanItem();
			item.setPlanId(plan.getId());
			item.setFromAreaId(draft.fromAreaId());
			item.setToAreaId(draft.toAreaId());
			item.setVehicleId(draft.vehicleId());
			item.setReason(draft.reason());
			item.setSortOrder(sortOrder++);
			this.itemMapper.insert(item);
			items.add(item);
		}
		this.operationLogService.record(BIZ_TYPE, plan.getId(), "GENERATE", null, STATUS_DRAFT, operatorId,
				plan.getTriggerReason());
		return new DispatchPlanGenerateVO(toPlanVO(plan, items), "已生成调度建议，等待人工确认");
	}

	public PageResult<DispatchPlanVO> list(PageQuery page, String status, LocalDateTime startTime,
			LocalDateTime endTime) {
		QueryWrapper<BizDispatchPlan> query = new QueryWrapper<>();
		String normalizedStatus = status == null ? "" : status.trim();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		if (startTime != null) {
			query.ge("generated_at", startTime);
		}
		if (endTime != null) {
			query.le("generated_at", endTime);
		}
		long total = this.planMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<DispatchPlanVO> list = this.planMapper.selectList(query).stream().map(this::toPlanVO).toList();
		return PageResult.of(list, total, page);
	}

	public DispatchPlanVO detail(Long id) {
		BizDispatchPlan plan = requirePlan(id);
		return toPlanVO(plan);
	}

	@Transactional
	public DispatchPlanVO updateItems(Long id, DispatchPlanUpdateRequest request, Long operatorId) {
		BizDispatchPlan plan = requirePlanForUpdate(id);
		if (!STATUS_DRAFT.equals(plan.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有草稿方案可以调整");
		}
		if (request == null || request.items() == null || request.items().isEmpty()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "调度明细不能为空");
		}
		Set<Long> vehicleIds = new HashSet<>();
		List<BizDispatchPlanItem> items = new ArrayList<>();
		int sortOrder = 0;
		for (DispatchPlanItemRequest requestItem : request.items()) {
			if (requestItem.fromAreaId() == null || requestItem.toAreaId() == null || requestItem.vehicleId() == null) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "调度明细字段不完整");
			}
			if (requestItem.fromAreaId().equals(requestItem.toAreaId())) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "调出与调入站点不能相同");
			}
			if (!vehicleIds.add(requestItem.vehicleId())) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "同一车辆不能重复出现在方案中");
			}
			if (this.areaMapper.selectById(requestItem.fromAreaId()) == null
					|| this.areaMapper.selectById(requestItem.toAreaId()) == null) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "站点不存在");
			}
			if (this.vehicleMapper.selectById(requestItem.vehicleId()) == null) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "车辆不存在");
			}
			BizDispatchPlanItem item = new BizDispatchPlanItem();
			item.setPlanId(id);
			item.setFromAreaId(requestItem.fromAreaId());
			item.setToAreaId(requestItem.toAreaId());
			item.setVehicleId(requestItem.vehicleId());
			item.setReason(requestItem.reason());
			item.setSortOrder(sortOrder++);
			items.add(item);
		}
		this.itemMapper.delete(new QueryWrapper<BizDispatchPlanItem>().eq("plan_id", id));
		for (BizDispatchPlanItem item : items) {
			this.itemMapper.insert(item);
		}
		this.operationLogService.record(BIZ_TYPE, id, "EDIT", STATUS_DRAFT, STATUS_DRAFT, operatorId, "调整调度明细");
		return toPlanVO(plan, items);
	}

	@Transactional
	public DispatchPlanVO confirm(Long id, String remark, Long operatorId) {
		BizDispatchPlan plan = requirePlanForUpdate(id);
		if (!STATUS_DRAFT.equals(plan.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有草稿方案可以确认");
		}
		LocalDateTime now = LocalDateTime.now();
		int updated = this.planMapper.update(null,
				new UpdateWrapper<BizDispatchPlan>().eq("id", id)
					.eq("status", STATUS_DRAFT)
					.set("status", STATUS_CONFIRMED)
					.set("confirmed_by", operatorId)
					.set("confirmed_at", now));
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有草稿方案可以确认");
		}
		this.operationLogService.record(BIZ_TYPE, id, "CONFIRM", STATUS_DRAFT, STATUS_CONFIRMED, operatorId, remark);
		plan.setStatus(STATUS_CONFIRMED);
		plan.setConfirmedBy(operatorId);
		plan.setConfirmedAt(now);
		return toPlanVO(plan);
	}

	@Transactional
	public DispatchPlanVO reject(Long id, String reason, Long operatorId) {
		BizDispatchPlan plan = requirePlanForUpdate(id);
		if (!STATUS_DRAFT.equals(plan.getStatus())) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有草稿方案可以驳回");
		}
		String rejectReason = reason == null ? "" : reason.trim();
		if (rejectReason.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "驳回原因不能为空");
		}
		int updated = this.planMapper.update(null,
				new UpdateWrapper<BizDispatchPlan>().eq("id", id)
					.eq("status", STATUS_DRAFT)
					.set("status", STATUS_REJECTED)
					.set("rejected_by", operatorId)
					.set("reject_reason", rejectReason));
		if (updated != 1) {
			throw new BusinessException(ErrorCode.INVALID_STATE, "只有草稿方案可以驳回");
		}
		this.operationLogService.record(BIZ_TYPE, id, "REJECT", STATUS_DRAFT, STATUS_REJECTED, operatorId,
				rejectReason);
		plan.setStatus(STATUS_REJECTED);
		plan.setRejectedBy(operatorId);
		plan.setRejectReason(rejectReason);
		return toPlanVO(plan);
	}

	private List<BizArea> listStations(List<Long> areaIds) {
		QueryWrapper<BizArea> query = new QueryWrapper<>();
		query.eq("area_type", "STATION").eq("status", 1);
		if (areaIds != null && !areaIds.isEmpty()) {
			query.in("id", areaIds);
		}
		query.orderByAsc("sort_order").orderByAsc("id");
		return this.areaMapper.selectList(query);
	}

	private Map<Long, List<BizVehicle>> groupVehiclesByArea() {
		return this.vehicleMapper.selectList(new QueryWrapper<BizVehicle>().isNotNull("current_area_id"))
			.stream()
			.collect(Collectors.groupingBy(BizVehicle::getCurrentAreaId));
	}

	private boolean isRentable(BizVehicle vehicle) {
		return "AVAILABLE".equals(vehicle.getStatus())
				&& (vehicle.getFaultFlag() == null || vehicle.getFaultFlag() == 0);
	}

	private void validateRule(int shortageThreshold, int surplusThreshold, int minBatteryLevel) {
		if (shortageThreshold < 0) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "缺车阈值不能为负数");
		}
		if (surplusThreshold < shortageThreshold) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "盈余阈值不能小于缺车阈值");
		}
		if (minBatteryLevel < 0 || minBatteryLevel > 100) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "最低电量必须在 0-100");
		}
	}

	private BizDispatchPlan requirePlan(Long id) {
		BizDispatchPlan plan = this.planMapper.selectById(id);
		if (plan == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "调度方案不存在");
		}
		return plan;
	}

	private BizDispatchPlan requirePlanForUpdate(Long id) {
		BizDispatchPlan plan = this.planMapper
			.selectOne(new QueryWrapper<BizDispatchPlan>().eq("id", id).last("FOR UPDATE"));
		if (plan == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "调度方案不存在");
		}
		return plan;
	}

	private String generatePlanNo() {
		return "DP" + NO_FORMATTER.format(LocalDateTime.now()) + ThreadLocalRandom.current().nextInt(1000, 10000);
	}

	private DispatchPlanVO toPlanVO(BizDispatchPlan plan) {
		return toPlanVO(plan,
				this.itemMapper.selectList(new QueryWrapper<BizDispatchPlanItem>().eq("plan_id", plan.getId())
					.orderByAsc("sort_order")
					.orderByAsc("id")));
	}

	private DispatchPlanVO toPlanVO(BizDispatchPlan plan, List<BizDispatchPlanItem> items) {
		List<DispatchPlanItemVO> itemVOs = items.stream()
			.map(item -> new DispatchPlanItemVO(item.getId(), item.getFromAreaId(), item.getToAreaId(),
					item.getVehicleId(), item.getReason()))
			.toList();
		return new DispatchPlanVO(plan.getId(), plan.getPlanNo(), plan.getStatus(), plan.getTriggerReason(),
				plan.getGeneratedAt(), plan.getConfirmedBy(), plan.getConfirmedAt(), plan.getRejectedBy(),
				plan.getRejectReason(), itemVOs);
	}

	private record ItemDraft(Long fromAreaId, Long toAreaId, Long vehicleId, String reason) {
	}

	private static final class SourceState {

		private final BizArea area;

		private final List<BizVehicle> vehicles;

		private int remaining;

		private int used;

		private SourceState(BizArea area, List<BizVehicle> vehicles, int remaining) {
			this.area = area;
			this.vehicles = vehicles;
			this.remaining = remaining;
		}

		private BizArea area() {
			return this.area;
		}

		private List<BizVehicle> vehicles() {
			return this.vehicles;
		}

		private int remaining() {
			return this.remaining;
		}

		private int used() {
			return this.used;
		}

		private void take(int count) {
			this.remaining -= count;
			this.used += count;
		}

	}

	private static final class DestinationState {

		private final BizArea area;

		private int remaining;

		private DestinationState(BizArea area, int remaining) {
			this.area = area;
			this.remaining = remaining;
		}

		private BizArea area() {
			return this.area;
		}

		private int remaining() {
			return this.remaining;
		}

		private void take(int count) {
			this.remaining -= count;
		}

	}

}
