package com.jinjiang.ebike.module.dispatch.dto;

import java.time.LocalDateTime;

public record DispatchTaskVO(Long id, String taskNo, Long planId, Long itemId, Long vehicleId, Long fromAreaId,
		Long toAreaId, Long assigneeId, String status, Long createdBy, LocalDateTime startedAt,
		LocalDateTime finishedAt, String resultRemark, LocalDateTime createdAt) {
}
