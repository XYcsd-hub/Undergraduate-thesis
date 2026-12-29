package com.jinjiang.ebike.module.auth.controller;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.auth.dto.CreateRoleRequest;
import com.jinjiang.ebike.module.auth.dto.PermissionVO;
import com.jinjiang.ebike.module.auth.dto.RoleDetailVO;
import com.jinjiang.ebike.module.auth.dto.UpdateRolePermissionsRequest;
import com.jinjiang.ebike.module.auth.service.RoleAdminService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1)
public class RoleAdminController {

	private final RoleAdminService roleAdminService;

	public RoleAdminController(RoleAdminService roleAdminService) {
		this.roleAdminService = roleAdminService;
	}

	@GetMapping("/roles")
	@PreAuthorize("@permissionService.hasPermission('sys:role:list')")
	public ApiResponse<PageResult<RoleDetailVO>> listRoles(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String keyword) {
		return ApiResponse.success(this.roleAdminService.listRoles(new PageQuery(page, size), keyword));
	}

	@PostMapping("/roles")
	@PreAuthorize("@permissionService.hasPermission('sys:role:create')")
	public ApiResponse<RoleDetailVO> createRole(@Valid @RequestBody CreateRoleRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.roleAdminService.createRole(request, loginUser.id()));
	}

	@PutMapping("/roles/{id}/permissions")
	@PreAuthorize("@permissionService.hasPermission('sys:role:permission')")
	public ApiResponse<RoleDetailVO> updatePermissions(@PathVariable Long id,
			@Valid @RequestBody UpdateRolePermissionsRequest request, @AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse
			.success(this.roleAdminService.updatePermissions(id, request.permissionIds(), loginUser.id()));
	}

	@GetMapping("/permissions")
	@PreAuthorize("@permissionService.hasPermission('sys:permission:list')")
	public ApiResponse<List<PermissionVO>> listPermissions(@RequestParam(required = false) String type) {
		return ApiResponse.success(this.roleAdminService.listPermissions(type));
	}

}
