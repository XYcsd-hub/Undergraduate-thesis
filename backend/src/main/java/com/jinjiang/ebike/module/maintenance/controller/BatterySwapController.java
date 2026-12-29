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
import com.jinjiang.ebike.module.maintenance.dto.BatterySwapCreateRequest;
import com.jinjiang.ebike.module.maintenance.dto.BatterySwapVO;
import com.jinjiang.ebike.module.maintenance.service.BatterySwapService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/battery-swaps")
public class BatterySwapController {

	private final BatterySwapService batterySwapService;

	public BatterySwapController(BatterySwapService batterySwapService) {
		this.batterySwapService = batterySwapService;
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('batteryswap:create')")
	public ApiResponse<BatterySwapVO> create(@Valid @RequestBody BatterySwapCreateRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.batterySwapService.create(loginUser.id(), request));
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('batteryswap:list')")
	public ApiResponse<PageResult<BatterySwapVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) Long vehicleId,
			@RequestParam(required = false) String batteryNo,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
		return ApiResponse
			.success(this.batterySwapService.list(new PageQuery(page, size), vehicleId, batteryNo, startTime, endTime));
	}

}
