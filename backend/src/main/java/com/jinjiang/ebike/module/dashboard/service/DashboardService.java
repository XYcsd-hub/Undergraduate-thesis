package com.jinjiang.ebike.module.dashboard.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.module.dashboard.dto.DailyTrendVO;
import com.jinjiang.ebike.module.dashboard.dto.DashboardOverviewVO;
import com.jinjiang.ebike.module.dashboard.dto.DispatchStatsVO;
import com.jinjiang.ebike.module.dashboard.dto.PeriodVO;
import com.jinjiang.ebike.module.dashboard.dto.WorkOrderStatsVO;
import com.jinjiang.ebike.module.dispatch.dto.StationInventoryVO;
import com.jinjiang.ebike.module.dispatch.entity.BizDispatchPlan;
import com.jinjiang.ebike.module.dispatch.entity.BizDispatchPlanItem;
import com.jinjiang.ebike.module.dispatch.entity.BizDispatchTask;
import com.jinjiang.ebike.module.dispatch.mapper.BizDispatchPlanItemMapper;
import com.jinjiang.ebike.module.dispatch.mapper.BizDispatchPlanMapper;
import com.jinjiang.ebike.module.dispatch.mapper.BizDispatchTaskMapper;
import com.jinjiang.ebike.module.dispatch.service.DispatchService;
import com.jinjiang.ebike.module.maintenance.entity.BizWorkOrder;
import com.jinjiang.ebike.module.maintenance.mapper.BizWorkOrderMapper;
import com.jinjiang.ebike.module.rental.entity.BizRental;
import com.jinjiang.ebike.module.rental.mapper.BizRentalMapper;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

/**
 * F-11 dashboard aggregation. Metric definitions follow Q-10 / ADR-012: snapshot metrics
 * only depend on the area filter; period metrics use the selected date range.
 */
@Service
public class DashboardService {

	private final BizRentalMapper rentalMapper;

	private final BizVehicleMapper vehicleMapper;

	private final BizWorkOrderMapper workOrderMapper;

	private final BizDispatchPlanMapper planMapper;

	private final BizDispatchPlanItemMapper planItemMapper;

	private final BizDispatchTaskMapper taskMapper;

	private final DispatchService dispatchService;

	public DashboardService(BizRentalMapper rentalMapper, BizVehicleMapper vehicleMapper,
			BizWorkOrderMapper workOrderMapper, BizDispatchPlanMapper planMapper,
			BizDispatchPlanItemMapper planItemMapper, BizDispatchTaskMapper taskMapper,
			DispatchService dispatchService) {
		this.rentalMapper = rentalMapper;
		this.vehicleMapper = vehicleMapper;
		this.workOrderMapper = workOrderMapper;
		this.planMapper = planMapper;
		this.planItemMapper = planItemMapper;
		this.taskMapper = taskMapper;
		this.dispatchService = dispatchService;
	}

	public DashboardOverviewVO overview(LocalDate startDate, LocalDate endDate, Long areaId) {
		if (startDate == null || endDate == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "开始日期和结束日期不能为空");
		}
		if (endDate.isBefore(startDate)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "结束日期不能早于开始日期");
		}
		LocalDateTime from = startDate.atStartOfDay();
		LocalDateTime to = endDate.plusDays(1).atStartOfDay();
		List<BizVehicle> snapshotVehicles = vehiclesByArea(areaId);
		long totalVehicles = snapshotVehicles.size();
		long availableVehicles = snapshotVehicles.stream().filter(v -> "AVAILABLE".equals(v.getStatus())).count();
		long inUseVehicles = snapshotVehicles.stream().filter(v -> "IN_USE".equals(v.getStatus())).count();
		long faultVehicles = snapshotVehicles.stream().filter(v -> "FAULT".equals(v.getStatus())).count();
		List<BizVehicle> operationalVehicles = snapshotVehicles.stream()
			.filter(vehicle -> !"DISABLED".equals(vehicle.getStatus()))
			.toList();
		Set<Long> operationalIds = operationalVehicles.stream().map(BizVehicle::getId).collect(Collectors.toSet());
		double vehicleUsageRate = vehicleUsageRate(operationalVehicles, operationalIds, from, to);
		List<BizWorkOrder> workOrders = workOrders(areaId, operationalIds, from, to);
		WorkOrderStatsVO workOrderStats = workOrderStats(workOrders);
		double workOrderCompletionRate = percentage(workOrderStats.completed(), workOrderStats.total());
		DispatchStatsVO dispatchStats = dispatchStats(areaId, from, to);
		double dispatchCompletionRate = percentage(dispatchStats.taskCompletedCount(), dispatchStats.taskCount());
		List<DailyTrendVO> dailyTrend = dailyTrend(startDate, endDate, operationalIds, areaId, workOrders);
		List<StationInventoryVO> inventory = this.dispatchService.inventory()
			.stream()
			.filter(item -> areaId == null || areaId.equals(item.areaId()))
			.toList();
		return new DashboardOverviewVO(new PeriodVO(startDate, endDate), totalVehicles, availableVehicles,
				inUseVehicles, faultVehicles, vehicleUsageRate, workOrders.size(), workOrderCompletionRate,
				dispatchCompletionRate, inventory, workOrderStats, dispatchStats, dailyTrend, LocalDateTime.now());
	}

	private List<BizVehicle> vehiclesByArea(Long areaId) {
		QueryWrapper<BizVehicle> query = new QueryWrapper<>();
		if (areaId != null) {
			query.eq("current_area_id", areaId);
		}
		return this.vehicleMapper.selectList(query);
	}

	private double vehicleUsageRate(List<BizVehicle> operationalVehicles, Set<Long> operationalIds, LocalDateTime from,
			LocalDateTime to) {
		if (operationalVehicles.isEmpty()) {
			return 0.0;
		}
		List<BizRental> rentals = this.rentalMapper.selectList(new QueryWrapper<BizRental>().ge("start_time", from)
			.lt("start_time", to)
			.in("vehicle_id", operationalIds));
		long usedVehicles = rentals.stream().map(BizRental::getVehicleId).distinct().count();
		return BigDecimal.valueOf(usedVehicles * 100L)
			.divide(BigDecimal.valueOf(operationalVehicles.size()), 2, RoundingMode.HALF_UP)
			.doubleValue();
	}

	private List<BizWorkOrder> workOrders(Long areaId, Set<Long> operationalIds, LocalDateTime from, LocalDateTime to) {
		QueryWrapper<BizWorkOrder> query = new QueryWrapper<>();
		query.ge("created_at", from).lt("created_at", to);
		if (areaId != null) {
			if (operationalIds.isEmpty()) {
				return List.of();
			}
			query.in("vehicle_id", operationalIds);
		}
		return this.workOrderMapper.selectList(query);
	}

	private WorkOrderStatsVO workOrderStats(List<BizWorkOrder> workOrders) {
		long total = workOrders.size();
		long repairing = workOrders.stream().filter(order -> "REPAIRING".equals(order.getStatus())).count();
		long completed = workOrders.stream().filter(order -> "COMPLETED".equals(order.getStatus())).count();
		long pending = total - repairing - completed;
		return new WorkOrderStatsVO(total, pending, repairing, completed);
	}

	private DispatchStatsVO dispatchStats(Long areaId, LocalDateTime from, LocalDateTime to) {
		QueryWrapper<BizDispatchPlan> query = new QueryWrapper<>();
		query.ge("generated_at", from).lt("generated_at", to);
		if (areaId != null) {
			List<Long> planIds = this.planItemMapper
				.selectList(new QueryWrapper<BizDispatchPlanItem>()
					.and(wrapper -> wrapper.eq("from_area_id", areaId).or().eq("to_area_id", areaId)))
				.stream()
				.map(BizDispatchPlanItem::getPlanId)
				.distinct()
				.toList();
			if (planIds.isEmpty()) {
				return new DispatchStatsVO(0, 0, 0, 0, 0);
			}
			query.in("id", planIds);
		}
		List<BizDispatchPlan> plans = this.planMapper.selectList(query);
		long confirmed = plans.stream().filter(plan -> "CONFIRMED".equals(plan.getStatus())).count();
		long rejected = plans.stream().filter(plan -> "REJECTED".equals(plan.getStatus())).count();
		QueryWrapper<BizDispatchTask> taskQuery = new QueryWrapper<>();
		taskQuery.ge("created_at", from).lt("created_at", to);
		if (areaId != null) {
			taskQuery.and(wrapper -> wrapper.eq("from_area_id", areaId).or().eq("to_area_id", areaId));
		}
		List<BizDispatchTask> tasks = this.taskMapper.selectList(taskQuery);
		long taskCompleted = tasks.stream().filter(task -> "COMPLETED".equals(task.getStatus())).count();
		return new DispatchStatsVO(plans.size(), confirmed, rejected, tasks.size(), taskCompleted);
	}

	private List<DailyTrendVO> dailyTrend(LocalDate startDate, LocalDate endDate, Set<Long> operationalIds, Long areaId,
			List<BizWorkOrder> workOrders) {
		LocalDateTime from = startDate.atStartOfDay();
		LocalDateTime to = endDate.plusDays(1).atStartOfDay();
		Map<LocalDate, Long> rentalByDate = new java.util.HashMap<>();
		if (!operationalIds.isEmpty() || areaId == null) {
			QueryWrapper<BizRental> query = new QueryWrapper<>();
			query.ge("start_time", from).lt("start_time", to);
			if (!operationalIds.isEmpty()) {
				query.in("vehicle_id", operationalIds);
			}
			for (BizRental rental : this.rentalMapper.selectList(query)) {
				LocalDate date = rental.getStartTime().toLocalDate();
				rentalByDate.merge(date, 1L, Long::sum);
			}
		}
		Map<LocalDate, Long> orderByDate = workOrders.stream()
			.filter(order -> order.getCreatedAt() != null)
			.collect(Collectors.groupingBy(order -> order.getCreatedAt().toLocalDate(), Collectors.counting()));
		List<DailyTrendVO> trend = new ArrayList<>();
		for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
			trend.add(new DailyTrendVO(date, rentalByDate.getOrDefault(date, 0L), orderByDate.getOrDefault(date, 0L)));
		}
		return trend;
	}

	private double percentage(long numerator, long denominator) {
		if (denominator <= 0) {
			return 0.0;
		}
		return BigDecimal.valueOf(numerator * 100L)
			.divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP)
			.doubleValue();
	}

}
