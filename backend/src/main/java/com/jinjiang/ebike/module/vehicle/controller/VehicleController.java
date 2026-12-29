package com.jinjiang.ebike.module.vehicle.controller;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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
import com.jinjiang.ebike.module.vehicle.dto.VehicleChargingRequest;
import com.jinjiang.ebike.module.vehicle.dto.VehicleCreateRequest;
import com.jinjiang.ebike.module.vehicle.dto.VehicleLiveVO;
import com.jinjiang.ebike.module.vehicle.dto.VehicleStatusUpdateRequest;
import com.jinjiang.ebike.module.vehicle.dto.VehicleUpdateRequest;
import com.jinjiang.ebike.module.vehicle.dto.VehicleVO;
import com.jinjiang.ebike.module.vehicle.service.VehicleService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/vehicles")
public class VehicleController {

	private final VehicleService vehicleService;

	public VehicleController(VehicleService vehicleService) {
		this.vehicleService = vehicleService;
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('vehicle:read')")
	public ApiResponse<PageResult<VehicleVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String keyword,
			@RequestParam(required = false) Long areaId, @RequestParam(required = false) String status,
			@RequestParam(required = false) Integer faultFlag) {
		return ApiResponse
			.success(this.vehicleService.list(new PageQuery(page, size), keyword, areaId, status, faultFlag));
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('vehicle:manage')")
	public ApiResponse<VehicleVO> create(@Valid @RequestBody VehicleCreateRequest request) {
		return ApiResponse.success(this.vehicleService.create(request));
	}

	@PutMapping("/{id}")
	@PreAuthorize("@permissionService.hasPermission('vehicle:manage')")
	public ApiResponse<VehicleVO> update(@PathVariable Long id, @RequestBody VehicleUpdateRequest request) {
		return ApiResponse.success(this.vehicleService.update(id, request));
	}

	@GetMapping("/live")
	@PreAuthorize("@permissionService.hasPermission('vehicle:read')")
	public ApiResponse<List<VehicleLiveVO>> live(@RequestParam(required = false) Long areaId,
			@RequestParam(required = false) String status, @RequestParam(required = false) Integer batteryMin,
			@RequestParam(required = false) Integer batteryMax, @RequestParam(required = false) @DateTimeFormat(
					iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime updatedAfter) {
		return ApiResponse.success(this.vehicleService.listLive(areaId, status, batteryMin, batteryMax, updatedAfter));
	}

	@PostMapping("/{id}/status")
	@PreAuthorize("@permissionService.hasPermission('vehicle:status:update')")
	public ApiResponse<VehicleLiveVO> updateStatus(@PathVariable Long id,
			@Valid @RequestBody VehicleStatusUpdateRequest request) {
		return ApiResponse.success(this.vehicleService.updateStatus(id, request));
	}

	@PostMapping("/{id}/charging/start")
	@PreAuthorize("@permissionService.hasPermission('vehicle:status:update')")
	public ApiResponse<VehicleLiveVO> startCharging(@PathVariable Long id,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.vehicleService.startCharging(id, loginUser.id()));
	}

	@PostMapping("/{id}/charging/end")
	@PreAuthorize("@permissionService.hasPermission('vehicle:status:update')")
	public ApiResponse<VehicleLiveVO> endCharging(@PathVariable Long id,
			@Valid @RequestBody(required = false) VehicleChargingRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.vehicleService.endCharging(id, request, loginUser.id()));
	}

}
