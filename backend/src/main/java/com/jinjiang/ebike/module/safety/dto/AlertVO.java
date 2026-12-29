package com.jinjiang.ebike.module.safety.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AlertVO(Long id, String alertType, Long vehicleId, Long areaId, Long rentalId, BigDecimal longitude,
		BigDecimal latitude, LocalDateTime detectedAt, String description, String status, Long handledBy,
		LocalDateTime handledAt, String handleResult) {
}
