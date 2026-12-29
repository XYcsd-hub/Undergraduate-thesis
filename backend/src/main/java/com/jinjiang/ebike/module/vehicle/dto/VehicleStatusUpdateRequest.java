package com.jinjiang.ebike.module.vehicle.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VehicleStatusUpdateRequest(
		@NotNull(message = "经度不能为空") @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,

		@NotNull(message = "纬度不能为空") @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,

		@NotNull(message = "电量不能为空") @Min(value = 0, message = "电量必须在 0-100") @Max(value = 100,
				message = "电量必须在 0-100") Integer batteryLevel,

		@NotNull(message = "故障标记不能为空") @Min(0) @Max(1) Integer faultFlag,

		@Size(max = 32, message = "故障码过长") String faultCode,

		@NotNull(message = "上报时间不能为空") LocalDateTime reportedAt,

		@Size(max = 16, message = "数据来源过长") String dataSource) {
}
