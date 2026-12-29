package com.jinjiang.ebike.module.dispatch.dto;

import jakarta.validation.constraints.NotNull;

public record DispatchTaskAssignRequest(@NotNull(message = "执行人不能为空") Long assigneeId) {
}
