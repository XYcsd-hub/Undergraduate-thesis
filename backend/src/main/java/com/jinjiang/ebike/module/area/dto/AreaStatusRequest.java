package com.jinjiang.ebike.module.area.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AreaStatusRequest(@NotNull(message = "状态不能为空") @Min(0) @Max(1) Integer status) {
}
