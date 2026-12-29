package com.jinjiang.ebike.module.rental.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record RentalFinishRequest(
		@NotNull(message = "经度不能为空") @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,

		@NotNull(message = "纬度不能为空") @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude) {
}
