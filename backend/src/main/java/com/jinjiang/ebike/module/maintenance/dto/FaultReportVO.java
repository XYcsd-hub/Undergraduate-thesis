package com.jinjiang.ebike.module.maintenance.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FaultReportVO(Long id, Long reporterId, Long vehicleId, String faultType, String description,
		BigDecimal longitude, BigDecimal latitude, Long photoFileId, LocalDateTime reportedAt, String status) {
}
