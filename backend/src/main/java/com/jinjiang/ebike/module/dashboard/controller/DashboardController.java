package com.jinjiang.ebike.module.dashboard.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.dashboard.dto.DashboardOverviewVO;
import com.jinjiang.ebike.module.dashboard.service.DashboardService;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/dashboard")
public class DashboardController {

	private final DashboardService dashboardService;

	public DashboardController(DashboardService dashboardService) {
		this.dashboardService = dashboardService;
	}

	@GetMapping("/overview")
	@PreAuthorize("@permissionService.hasPermission('dashboard:view')")
	public ApiResponse<DashboardOverviewVO> overview(
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
			@RequestParam(required = false) Long areaId) {
		return ApiResponse.success(this.dashboardService.overview(startDate, endDate, areaId));
	}

}
