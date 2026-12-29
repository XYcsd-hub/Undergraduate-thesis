package com.jinjiang.ebike.module.dispatch.dto;

import jakarta.validation.constraints.NotNull;

public record DispatchPlanItemRequest(@NotNull(message = "调出站点不能为空") Long fromAreaId,

		@NotNull(message = "调入站点不能为空") Long toAreaId,

		@NotNull(message = "车辆不能为空") Long vehicleId, String reason) {
}
