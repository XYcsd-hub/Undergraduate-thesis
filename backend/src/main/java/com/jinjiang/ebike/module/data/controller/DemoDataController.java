package com.jinjiang.ebike.module.data.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.data.service.DemoDataService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/admin/demo-data")
public class DemoDataController {

	private final DemoDataService demoDataService;

	public DemoDataController(DemoDataService demoDataService) {
		this.demoDataService = demoDataService;
	}

	@PostMapping("/reset")
	@PreAuthorize("@permissionService.hasPermission('demo:reset')")
	public ApiResponse<Void> reset(@AuthenticationPrincipal LoginUser loginUser) {
		this.demoDataService.reset(loginUser.id());
		return ApiResponse.success(null);
	}

}
