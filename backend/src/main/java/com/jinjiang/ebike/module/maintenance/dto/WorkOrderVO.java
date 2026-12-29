package com.jinjiang.ebike.module.maintenance.dto;

import java.time.LocalDateTime;

public record WorkOrderVO(Long id, String workOrderNo, Long vehicleId, String sourceType, Long sourceId,
		String description, String status, Long assigneeId, Long creatorId, LocalDateTime acceptedAt,
		LocalDateTime startedAt, LocalDateTime completedAt, String repairResult, Long verifiedBy,
		LocalDateTime verifiedAt, String verifyResult) {
}
