package com.jinjiang.ebike.module.dispatch.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

public record DispatchPlanUpdateRequest(@NotEmpty(message = "调度明细不能为空") List<@Valid DispatchPlanItemRequest> items) {
}
