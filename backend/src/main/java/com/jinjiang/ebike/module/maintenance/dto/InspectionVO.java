package com.jinjiang.ebike.module.maintenance.dto;

import java.time.LocalDateTime;

public record InspectionVO(Long id, Long inspectorId, Long vehicleId, Long areaId, LocalDateTime inspectionTime,
		String inspectionResult, String issueDescription, Long photoFileId) {
}
