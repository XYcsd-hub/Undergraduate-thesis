package com.jinjiang.ebike.module.rental.dto;

public record RentalFinishVO(RentalVO rental, Long areaId, boolean withinAllowedArea, Long alertId, String message) {
}
