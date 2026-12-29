package com.jinjiang.ebike.module.auth.dto;

import java.util.List;

public record RoleDetailVO(Long id, String code, String name, String description, Integer status,
		List<Long> permissionIds) {
}
