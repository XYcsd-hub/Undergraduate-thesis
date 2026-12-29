package com.jinjiang.ebike.module.vehicle.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record VehicleVO(Long id, String vehicleNo, String status, Integer batteryLevel, Long currentBatteryId,
		Long currentAreaId, BigDecimal longitude, BigDecimal latitude, LocalDateTime locationUpdatedAt,
		String dataSource, Integer faultFlag, String faultCode) {
}
