package com.jinjiang.ebike.module.maintenance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WorkOrderTransitionRequest(@NotBlank(message = "动作不能为空") @Size(max = 20, message = "动作过长") String action,

		@Size(max = 500, message = "维修结果过长") String repairResult,

		@Size(max = 20, message = "验收结论过长") String verifyResult,

		@Size(max = 500, message = "备注过长") String remark) {
}
