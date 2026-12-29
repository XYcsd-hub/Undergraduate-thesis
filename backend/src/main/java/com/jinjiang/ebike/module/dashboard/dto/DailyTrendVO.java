package com.jinjiang.ebike.module.dashboard.dto;

import java.time.LocalDate;

public record DailyTrendVO(LocalDate date, long rentalCount, long workOrderCount) {
}
