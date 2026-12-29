package com.jinjiang.ebike.module.dispatch.dto;

import java.time.LocalDateTime;
import java.util.List;

public record DispatchPlanVO(Long id, String planNo, String status, String triggerReason, LocalDateTime generatedAt,
		Long confirmedBy, LocalDateTime confirmedAt, Long rejectedBy, String rejectReason,
		List<DispatchPlanItemVO> items) {
}
