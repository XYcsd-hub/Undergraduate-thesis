package com.jinjiang.ebike.module.safety.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AlertHandleRequest(@NotBlank(message = "处理状态不能为空") @Size(max = 20) String status,

		@Size(max = 500, message = "处理结果过长") String handleResult) {
}
