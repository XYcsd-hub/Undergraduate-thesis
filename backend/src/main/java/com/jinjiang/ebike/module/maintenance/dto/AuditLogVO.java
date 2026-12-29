package com.jinjiang.ebike.module.maintenance.dto;

import java.time.LocalDateTime;

public record AuditLogVO(Long id, String bizType, Long bizId, String action, String fromStatus, String toStatus,
		Long operatorId, String remark, LocalDateTime createdAt) {
}
