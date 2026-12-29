package com.jinjiang.ebike.module.auth.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;

public record AssignRolesRequest(@NotNull(message = "角色列表不能为空") List<Long> roleIds) {
}
