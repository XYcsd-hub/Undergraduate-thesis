package com.jinjiang.ebike.module.vehicle.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record VehicleChargingRequest(
		@Min(value = 0, message = "电量必须在 0-100") @Max(value = 100, message = "电量必须在 0-100") Integer batteryLevel) {
}
