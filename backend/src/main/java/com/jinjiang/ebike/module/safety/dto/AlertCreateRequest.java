package com.jinjiang.ebike.module.safety.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AlertCreateRequest(@NotBlank(message = "告警类型不能为空") @Size(max = 30, message = "告警类型过长") String alertType,

		@NotNull(message = "车辆 ID 不能为空") Long vehicleId, Long areaId,

		@DecimalMin(value = "-180.0", message = "经度范围必须在 -180 到 180 之间") @DecimalMax(value = "180.0",
				message = "经度范围必须在 -180 到 180 之间") BigDecimal longitude,
		@DecimalMin(value = "-90.0", message = "纬度范围必须在 -90 到 90 之间") @DecimalMax(value = "90.0",
				message = "纬度范围必须在 -90 到 90 之间") BigDecimal latitude,

		@NotBlank(message = "告警描述不能为空") @Size(max = 500, message = "告警描述过长") String description) {
}
