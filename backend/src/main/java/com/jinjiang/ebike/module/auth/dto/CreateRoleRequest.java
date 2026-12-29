package com.jinjiang.ebike.module.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateRoleRequest(@NotBlank(message = "角色编码不能为空") @Size(max = 50, message = "角色编码过长") String code,

		@NotBlank(message = "角色名称不能为空") @Size(max = 50, message = "角色名称过长") String name,

		@Size(max = 200, message = "角色描述过长") String description) {
}
