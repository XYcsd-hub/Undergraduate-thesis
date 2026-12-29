package com.jinjiang.ebike.security;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Authenticated user principal loaded from MySQL on each request.
 */
public record LoginUser(Long id, String username, String displayName, Integer status, List<RoleInfo> roles,
		List<String> permissions, LocalDateTime lastLoginAt) {

	public LoginUser {
		roles = roles == null ? List.of() : List.copyOf(roles);
		permissions = permissions == null ? List.of() : List.copyOf(permissions);
	}

	public List<String> roleCodes() {
		return this.roles.stream().map(RoleInfo::code).toList();
	}

	public record RoleInfo(Long id, String code, String name) {
	}

}
