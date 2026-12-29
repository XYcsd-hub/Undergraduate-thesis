package com.jinjiang.ebike.module.safety.controller;

import java.time.LocalDateTime;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.safety.dto.AlertCreateRequest;
import com.jinjiang.ebike.module.safety.dto.AlertHandleRequest;
import com.jinjiang.ebike.module.safety.dto.AlertVO;
import com.jinjiang.ebike.module.safety.service.AlertService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/alerts")
public class AlertController {

	private final AlertService alertService;

	public AlertController(AlertService alertService) {
		this.alertService = alertService;
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('alert:list')")
	public ApiResponse<PageResult<AlertVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String alertType,
			@RequestParam(required = false) String status, @RequestParam(required = false) Long vehicleId,
			@RequestParam(required = false) Long areaId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
		return ApiResponse.success(this.alertService.list(new PageQuery(page, size), alertType, status, vehicleId,
				areaId, startTime, endTime));
	}

	@GetMapping("/{id}")
	@PreAuthorize("@permissionService.hasPermission('alert:list')")
	public ApiResponse<AlertVO> detail(@PathVariable Long id) {
		return ApiResponse.success(this.alertService.detail(id));
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('alert:create')")
	public ApiResponse<AlertVO> create(@Valid @RequestBody AlertCreateRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.alertService.createManual(loginUser.id(), request));
	}

	@PostMapping("/{id}/handle")
	@PreAuthorize("@permissionService.hasPermission('alert:handle')")
	public ApiResponse<AlertVO> handle(@PathVariable Long id, @Valid @RequestBody AlertHandleRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse
			.success(this.alertService.handle(id, request.status(), request.handleResult(), loginUser.id()));
	}

}
