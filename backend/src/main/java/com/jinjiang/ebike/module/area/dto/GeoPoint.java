package com.jinjiang.ebike.module.area.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;

public record GeoPoint(@NotNull(message = "经度不能为空") BigDecimal lng, @NotNull(message = "纬度不能为空") BigDecimal lat) {
}
