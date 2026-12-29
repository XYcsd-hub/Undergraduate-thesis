package com.jinjiang.ebike.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(@NotBlank(message = "用户名不能为空") @Size(max = 50, message = "用户名过长") String username,

		@NotBlank(message = "密码不能为空") @Size(max = 100, message = "密码过长") String password) {
}
