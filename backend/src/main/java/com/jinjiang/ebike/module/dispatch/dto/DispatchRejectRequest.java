package com.jinjiang.ebike.module.dispatch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DispatchRejectRequest(
		@NotBlank(message = "驳回原因不能为空") @Size(max = 500, message = "驳回原因过长") String reason) {
}
