package com.jinjiang.ebike.security;

import java.util.Arrays;
import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * RBAC permission checks for @PreAuthorize expressions.
 *
 * <p>
 * Role ADMIN is a bootstrap super-administrator role and passes every permission check.
 * Other roles must hold the exact permission code granted through sys_role_permission.
 */
@Component("permissionService")
public class PermissionService {

	private static final String ADMIN_ROLE = "ADMIN";

	public boolean hasPermission(String permission) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !authentication.isAuthenticated()
				|| !(authentication.getPrincipal() instanceof LoginUser user)) {
			return false;
		}
		List<LoginUser.RoleInfo> roles = user.roles();
		if (roles.stream().anyMatch(role -> ADMIN_ROLE.equalsIgnoreCase(role.code()))) {
			return true;
		}
		return user.permissions().contains(permission);
	}

	public boolean hasAnyPermission(String... permissions) {
		return Arrays.stream(permissions).anyMatch(this::hasPermission);
	}

}
