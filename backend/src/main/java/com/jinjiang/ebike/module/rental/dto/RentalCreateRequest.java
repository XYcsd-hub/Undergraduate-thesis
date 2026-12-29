package com.jinjiang.ebike.module.rental.dto;

import jakarta.validation.constraints.NotNull;

public record RentalCreateRequest(@NotNull(message = "车辆 ID 不能为空") Long vehicleId, Long reservationId) {
}
