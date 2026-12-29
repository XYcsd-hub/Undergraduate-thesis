package com.jinjiang.ebike.module.maintenance.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record InspectionCreateRequest(@NotNull(message = "车辆 ID 不能为空") Long vehicleId, Long areaId,
		LocalDateTime inspectionTime,
		@NotBlank(message = "巡检结果不能为空") @Size(max = 16, message = "巡检结果过长") String inspectionResult,

		@Size(max = 500, message = "问题描述过长") String issueDescription, Long photoFileId) {
}
