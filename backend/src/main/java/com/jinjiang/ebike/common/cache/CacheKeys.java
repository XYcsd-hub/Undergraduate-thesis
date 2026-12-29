package com.jinjiang.ebike.common.cache;

import java.time.Duration;

/**
 * Centralized Redis cache keys and initial TTLs agreed in docs/architecture.md 7.5.
 */
public final class CacheKeys {

	public static final Duration VEHICLE_LIVE_TTL = Duration.ofSeconds(10);

	public static final Duration INVENTORY_AREAS_TTL = Duration.ofSeconds(10);

	public static final Duration DASHBOARD_OVERVIEW_TTL = Duration.ofSeconds(60);

	private CacheKeys() {
	}

	public static String vehicleLive(long vehicleId) {
		return "ebike:live:" + vehicleId;
	}

	public static String inventoryAreas() {
		return "ebike:inventory:areas";
	}

	public static String dashboardOverview(String startDate, String endDate, Long areaId) {
		return "ebike:dashboard:overview:" + startDate + ":" + endDate + ":" + (areaId == null ? "all" : areaId);
	}

}
