package com.jinjiang.ebike.module.maintenance.dto;

import jakarta.validation.constraints.NotNull;

public record WorkOrderAssignRequest(@NotNull(message = "处理人不能为空") Long assigneeId) {
}
