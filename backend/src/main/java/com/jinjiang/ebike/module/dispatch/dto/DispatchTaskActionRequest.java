package com.jinjiang.ebike.module.dispatch.dto;

import jakarta.validation.constraints.Size;

public record DispatchTaskActionRequest(@Size(max = 500, message = "备注过长") String resultRemark) {
}
