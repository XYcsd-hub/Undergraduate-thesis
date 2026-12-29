package com.jinjiang.ebike.module.vehicle.controller;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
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
import com.jinjiang.ebike.module.vehicle.dto.BatteryCreateRequest;
import com.jinjiang.ebike.module.vehicle.dto.BatteryVO;
import com.jinjiang.ebike.module.vehicle.service.BatteryService;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/batteries")
public class BatteryController {

	private final BatteryService batteryService;

	public BatteryController(BatteryService batteryService) {
		this.batteryService = batteryService;
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('battery:read')")
	public ApiResponse<PageResult<BatteryVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String keyword,
			@RequestParam(required = false) String status) {
		return ApiResponse.success(this.batteryService.list(new PageQuery(page, size), keyword, status));
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('battery:manage')")
	public ApiResponse<BatteryVO> create(@Valid @RequestBody BatteryCreateRequest request) {
		return ApiResponse.success(this.batteryService.create(request));
	}

	@PutMapping("/{id}")
	@PreAuthorize("@permissionService.hasPermission('battery:manage')")
	public ApiResponse<BatteryVO> update(@PathVariable Long id, @Valid @RequestBody BatteryCreateRequest request) {
		return ApiResponse.success(this.batteryService.update(id, request));
	}

}
