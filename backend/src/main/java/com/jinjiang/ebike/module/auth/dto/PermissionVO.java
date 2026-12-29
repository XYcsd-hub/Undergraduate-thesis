package com.jinjiang.ebike.module.auth.dto;

public record PermissionVO(Long id, String code, String name, String permissionType, Long parentId, String routePath,
		Integer sortOrder, Integer status) {
}
