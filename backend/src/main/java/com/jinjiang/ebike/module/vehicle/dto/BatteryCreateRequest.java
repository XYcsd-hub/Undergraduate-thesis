package com.jinjiang.ebike.module.vehicle.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BatteryCreateRequest(@NotBlank(message = "电池编号不能为空") @Size(max = 32, message = "电池编号过长") String batteryNo,

		@Size(max = 20, message = "电池状态过长") String status,

		@Min(value = 0, message = "电量必须在 0-100") @Max(value = 100, message = "电量必须在 0-100") Integer batteryLevel,

		@Size(max = 200, message = "备注过长") String remark) {
}
