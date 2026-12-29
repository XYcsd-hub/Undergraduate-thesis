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
import com.jinjiang.ebike.module.maintenance.dto.InspectionCreateRequest;
import com.jinjiang.ebike.module.maintenance.dto.InspectionVO;
import com.jinjiang.ebike.module.maintenance.service.InspectionService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/inspections")
public class InspectionController {

	private final InspectionService inspectionService;

	public InspectionController(InspectionService inspectionService) {
		this.inspectionService = inspectionService;
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('inspection:create')")
	public ApiResponse<InspectionVO> create(@Valid @RequestBody InspectionCreateRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.inspectionService.create(loginUser.id(), request));
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('inspection:list')")
	public ApiResponse<PageResult<InspectionVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) Long vehicleId,
			@RequestParam(required = false) Long inspectorId, @RequestParam(required = false) String result,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
		return ApiResponse.success(this.inspectionService.list(new PageQuery(page, size), vehicleId, inspectorId,
				result, startTime, endTime));
	}

}
