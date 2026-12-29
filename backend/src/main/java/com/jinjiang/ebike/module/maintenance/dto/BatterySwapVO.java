package com.jinjiang.ebike.module.maintenance.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BatterySwapVO(Long id, Long vehicleId, Long oldBatteryId, Long newBatteryId, Integer oldBatteryLevel,
		Integer newBatteryLevel, Long operatorId, Long areaId, BigDecimal longitude, BigDecimal latitude,
		LocalDateTime swapTime, String remark) {
}
