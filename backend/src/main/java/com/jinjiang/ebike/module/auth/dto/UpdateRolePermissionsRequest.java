package com.jinjiang.ebike.module.auth.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;

public record UpdateRolePermissionsRequest(@NotNull(message = "权限列表不能为空") List<Long> permissionIds) {
}
