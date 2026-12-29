package com.jinjiang.ebike.module.maintenance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record WorkOrderCreateRequest(@NotNull(message = "车辆 ID 不能为空") Long vehicleId,

		@NotBlank(message = "来源类型不能为空") @Size(max = 20, message = "来源类型过长") String sourceType, Long sourceId,

		@NotBlank(message = "工单描述不能为空") @Size(max = 500, message = "工单描述过长") String description) {
}
