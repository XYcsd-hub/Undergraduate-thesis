package com.jinjiang.ebike.module.maintenance.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BatterySwapCreateRequest(@NotNull(message = "车辆 ID 不能为空") Long vehicleId,

		@NotNull(message = "原电池不能为空") Long oldBatteryId,

		@NotNull(message = "新电池不能为空") Long newBatteryId,

		@Min(value = 0, message = "原电池电量必须在 0-100") @Max(value = 100,
				message = "原电池电量必须在 0-100") Integer oldBatteryLevel,
		@Min(value = 0,
				message = "新电池电量必须在 0-100") @Max(value = 100, message = "新电池电量必须在 0-100") Integer newBatteryLevel,
		Long areaId,

		@DecimalMin(value = "-180.0", message = "经度范围必须在 -180 到 180 之间") @DecimalMax(value = "180.0",
				message = "经度范围必须在 -180 到 180 之间") BigDecimal longitude,
		@DecimalMin(value = "-90.0", message = "纬度范围必须在 -90 到 90 之间") @DecimalMax(value = "90.0",
				message = "纬度范围必须在 -90 到 90 之间") BigDecimal latitude,

		@Size(max = 200, message = "备注过长") String remark) {
}
