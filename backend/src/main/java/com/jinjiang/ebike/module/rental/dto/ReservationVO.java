package com.jinjiang.ebike.module.rental.dto;

import java.time.LocalDateTime;

public record ReservationVO(Long id, Long userId, Long vehicleId, Long areaId, String status, LocalDateTime reservedAt,
		LocalDateTime expiresAt, LocalDateTime cancelledAt, LocalDateTime convertedAt) {
}
