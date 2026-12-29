package com.jinjiang.ebike.module.maintenance.controller;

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

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderAssignRequest;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderCreateRequest;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderDetailVO;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderTransitionRequest;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderVO;
import com.jinjiang.ebike.module.maintenance.service.WorkOrderService;
import com.jinjiang.ebike.security.LoginUser;
import com.jinjiang.ebike.security.PermissionService;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/work-orders")
public class WorkOrderController {

	private final WorkOrderService workOrderService;

	private final PermissionService permissionService;

	public WorkOrderController(WorkOrderService workOrderService, PermissionService permissionService) {
		this.workOrderService = workOrderService;
		this.permissionService = permissionService;
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('workorder:create')")
	public ApiResponse<WorkOrderVO> create(@Valid @RequestBody WorkOrderCreateRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.workOrderService.create(loginUser.id(), request));
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('workorder:list')")
	public ApiResponse<PageResult<WorkOrderVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String status,
			@RequestParam(required = false) Long vehicleId, @RequestParam(required = false) Long assigneeId,
			@RequestParam(required = false) String sourceType,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
		return ApiResponse.success(this.workOrderService.list(new PageQuery(page, size), status, vehicleId, assigneeId,
				sourceType, startTime, endTime));
	}

	@GetMapping("/{id}")
	@PreAuthorize("@permissionService.hasPermission('workorder:list')")
	public ApiResponse<WorkOrderDetailVO> detail(@PathVariable Long id) {
		return ApiResponse.success(this.workOrderService.detail(id));
	}

	@PostMapping("/{id}/assign")
	@PreAuthorize("@permissionService.hasPermission('workorder:assign')")
	public ApiResponse<WorkOrderVO> assign(@PathVariable Long id, @Valid @RequestBody WorkOrderAssignRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.workOrderService.assign(id, request, loginUser.id()));
	}

	@PostMapping("/{id}/transitions")
	@PreAuthorize("@permissionService.hasPermission('workorder:handle')")
	public ApiResponse<WorkOrderVO> transition(@PathVariable Long id,
			@Valid @RequestBody WorkOrderTransitionRequest request, @AuthenticationPrincipal LoginUser loginUser) {
		if ("VERIFY".equalsIgnoreCase(request.action()) && !this.permissionService.hasPermission("workorder:verify")) {
			throw new BusinessException(ErrorCode.FORBIDDEN, "仅运营调度人员或管理员可以验收工单");
		}
		return ApiResponse.success(this.workOrderService.transition(id, request, loginUser.id()));
	}

}
