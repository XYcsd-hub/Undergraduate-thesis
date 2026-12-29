package com.jinjiang.ebike.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@NotBlank(message = "用户名不能为空") @Size(min = 2, max = 50, message = "用户名长度需在 2-50 之间") String username,

		@Size(max = 50, message = "显示名称过长") String displayName,

		@NotBlank(message = "密码不能为空") @Size(min = 6, max = 64, message = "密码长度需在 6-64 之间") String password,

		@NotBlank(message = "确认密码不能为空") String confirmPassword) {
}
