package com.jinjiang.ebike.support;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.security.LoginUser;

/**
 * Test-only protected endpoint used to verify RBAC and method security.
 */
@RestController
@RequestMapping(ApiPaths.API_V1 + "/test")
public class TestPermissionController {

	@GetMapping("/protected")
	@PreAuthorize("@permissionService.hasPermission('test:read')")
	public ApiResponse<Map<String, Object>> protectedEndpoint(@AuthenticationPrincipal LoginUser loginUser) {
		Map<String, Object> data = new LinkedHashMap<>();
		data.put("userId", loginUser.id());
		data.put("username", loginUser.username());
		return ApiResponse.success(data);
	}

}
