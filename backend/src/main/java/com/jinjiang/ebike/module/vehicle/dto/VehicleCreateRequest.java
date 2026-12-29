package com.jinjiang.ebike.module.vehicle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VehicleCreateRequest(@NotBlank(message = "车辆编号不能为空") @Size(max = 32, message = "车辆编号过长") String vehicleNo,

		Long currentBatteryId, Long currentAreaId) {
}
