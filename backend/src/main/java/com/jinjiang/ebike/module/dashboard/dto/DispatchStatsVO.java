package com.jinjiang.ebike.module.dashboard.dto;

public record DispatchStatsVO(long planCount, long confirmedCount, long rejectedCount, long taskCount,
		long taskCompletedCount) {
}
