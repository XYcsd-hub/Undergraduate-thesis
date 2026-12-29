package com.jinjiang.ebike.module.rental.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RentalVO(Long id, Long userId, Long vehicleId, Long reservationId, String status, Long startAreaId,
		BigDecimal startLng, BigDecimal startLat, LocalDateTime startTime, Long endAreaId, BigDecimal endLng,
		BigDecimal endLat, LocalDateTime endTime) {
}
