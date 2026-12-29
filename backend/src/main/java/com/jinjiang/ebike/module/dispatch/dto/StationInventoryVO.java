package com.jinjiang.ebike.module.dispatch.dto;

public record StationInventoryVO(Long areaId, String areaName, Integer capacity, long total, long available,
		long reserved, long inUse, long fault, long lowBattery) {
}
