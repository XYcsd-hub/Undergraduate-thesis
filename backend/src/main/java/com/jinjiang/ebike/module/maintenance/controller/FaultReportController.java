package com.jinjiang.ebike.module.maintenance.controller;

import java.time.LocalDateTime;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.maintenance.dto.FaultReportCreateRequest;
import com.jinjiang.ebike.module.maintenance.dto.FaultReportVO;
import com.jinjiang.ebike.module.maintenance.service.FaultReportService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/fault-reports")
public class FaultReportController {

	private final FaultReportService faultReportService;

	public FaultReportController(FaultReportService faultReportService) {
		this.faultReportService = faultReportService;
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('fault:create')")
	public ApiResponse<FaultReportVO> create(@Valid @RequestBody FaultReportCreateRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.faultReportService.create(loginUser.id(), request));
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasAnyPermission('fault:read', 'fault:create')")
	public ApiResponse<PageResult<FaultReportVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String status,
			@RequestParam(required = false) Long vehicleId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime,
			@AuthenticationPrincipal LoginUser loginUser) {
		boolean canReadAll = loginUser.roleCodes().contains("ADMIN") || loginUser.permissions().contains("fault:read");
		return ApiResponse.success(this.faultReportService.list(loginUser.id(), canReadAll, new PageQuery(page, size),
				status, vehicleId, startTime, endTime));
	}

}
