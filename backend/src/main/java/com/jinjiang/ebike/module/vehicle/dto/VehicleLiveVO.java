package com.jinjiang.ebike.module.vehicle.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record VehicleLiveVO(Long id, String vehicleNo, String status, Integer batteryLevel, BigDecimal longitude,
		BigDecimal latitude, LocalDateTime locationUpdatedAt, String dataSource, Integer faultFlag, Long currentAreaId,
		boolean stale) {
}
