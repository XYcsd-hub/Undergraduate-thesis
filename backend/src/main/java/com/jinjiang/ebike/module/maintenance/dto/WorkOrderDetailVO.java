package com.jinjiang.ebike.module.maintenance.dto;

import java.util.List;

public record WorkOrderDetailVO(WorkOrderVO workOrder, List<WorkOrderLogVO> logs) {
}
