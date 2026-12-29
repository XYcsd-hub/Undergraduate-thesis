package com.jinjiang.ebike.module.dispatch.dto;

public record DispatchRuleOverrides(Integer shortageThreshold, Integer surplusThreshold, Integer minBatteryLevel) {
}
