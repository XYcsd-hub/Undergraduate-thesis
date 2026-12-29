package com.jinjiang.ebike.module.dispatch.dto;

public record DispatchPlanItemVO(Long id, Long fromAreaId, Long toAreaId, Long vehicleId, String reason) {
}
