package com.jinjiang.ebike.module.dashboard.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.jinjiang.ebike.module.dispatch.dto.StationInventoryVO;

public record DashboardOverviewVO(PeriodVO period, long totalVehicles, long availableVehicles, long inUseVehicles,
		long faultVehicles, double vehicleUsageRate, long faultFrequency, double workOrderCompletionRate,
		double dispatchCompletionRate, List<StationInventoryVO> stationSupplyDemand, WorkOrderStatsVO workOrderStats,
		DispatchStatsVO dispatchStats, List<DailyTrendVO> dailyTrend, LocalDateTime generatedAt) {
}
