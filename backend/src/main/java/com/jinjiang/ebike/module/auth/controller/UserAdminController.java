package com.jinjiang.ebike.module.auth.controller;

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
import com.jinjiang.ebike.module.auth.dto.AssignRolesRequest;
import com.jinjiang.ebike.module.auth.dto.CreateUserRequest;
import com.jinjiang.ebike.module.auth.dto.UpdateUserStatusRequest;
import com.jinjiang.ebike.module.auth.dto.UserVO;
import com.jinjiang.ebike.module.auth.service.UserAdminService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/users")
public class UserAdminController {

	private final UserAdminService userAdminService;

	public UserAdminController(UserAdminService userAdminService) {
		this.userAdminService = userAdminService;
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('sys:user:list')")
	public ApiResponse<PageResult<UserVO>> listUsers(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String keyword,
			@RequestParam(required = false) String roleCode, @RequestParam(required = false) Integer status) {
		return ApiResponse
			.success(this.userAdminService.listUsers(new PageQuery(page, size), keyword, roleCode, status));
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('sys:user:create')")
	public ApiResponse<UserVO> createUser(@Valid @RequestBody CreateUserRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.userAdminService.createUser(request, loginUser.id()));
	}

	@PutMapping("/{id}/roles")
	@PreAuthorize("@permissionService.hasPermission('sys:user:update')")
	public ApiResponse<UserVO> updateRoles(@PathVariable Long id, @Valid @RequestBody AssignRolesRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.userAdminService.updateRoles(id, request.roleIds(), loginUser.id()));
	}

	@PutMapping("/{id}/status")
	@PreAuthorize("@permissionService.hasPermission('sys:user:status')")
	public ApiResponse<UserVO> updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateUserStatusRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.userAdminService.updateStatus(id, request.status(), loginUser.id()));
	}

}
