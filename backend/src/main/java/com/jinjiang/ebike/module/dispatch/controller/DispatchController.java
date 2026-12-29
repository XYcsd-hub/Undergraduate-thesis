package com.jinjiang.ebike.module.dispatch.controller;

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
import com.jinjiang.ebike.module.dispatch.dto.DispatchConfirmRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchGenerateRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanGenerateVO;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanUpdateRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanVO;
import com.jinjiang.ebike.module.dispatch.dto.DispatchRejectRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchTaskActionRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchTaskAssignRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchTaskVO;
import com.jinjiang.ebike.module.dispatch.dto.StationInventoryVO;
import com.jinjiang.ebike.module.dispatch.service.DispatchService;
import com.jinjiang.ebike.module.dispatch.service.DispatchTaskService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/dispatch")
public class DispatchController {

	private final DispatchService dispatchService;

	private final DispatchTaskService dispatchTaskService;

	public DispatchController(DispatchService dispatchService, DispatchTaskService dispatchTaskService) {
		this.dispatchService = dispatchService;
		this.dispatchTaskService = dispatchTaskService;
	}

	@GetMapping("/inventory")
	@PreAuthorize("@permissionService.hasPermission('dispatch:view')")
	public ApiResponse<List<StationInventoryVO>> inventory() {
		return ApiResponse.success(this.dispatchService.inventory());
	}

	@PostMapping("/plans/generate")
	@PreAuthorize("@permissionService.hasPermission('dispatch:generate')")
	public ApiResponse<DispatchPlanGenerateVO> generate(@RequestBody(required = false) DispatchGenerateRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.dispatchService.generate(loginUser.id(), request));
	}

	@GetMapping("/plans")
	@PreAuthorize("@permissionService.hasPermission('dispatch:view')")
	public ApiResponse<PageResult<DispatchPlanVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String status,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
		return ApiResponse.success(this.dispatchService.list(new PageQuery(page, size), status, startTime, endTime));
	}

	@GetMapping("/plans/{id}")
	@PreAuthorize("@permissionService.hasPermission('dispatch:view')")
	public ApiResponse<DispatchPlanVO> detail(@PathVariable Long id) {
		return ApiResponse.success(this.dispatchService.detail(id));
	}

	@PutMapping("/plans/{id}")
	@PreAuthorize("@permissionService.hasPermission('dispatch:edit')")
	public ApiResponse<DispatchPlanVO> update(@PathVariable Long id,
			@Valid @RequestBody DispatchPlanUpdateRequest request, @AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.dispatchService.updateItems(id, request, loginUser.id()));
	}

	@PostMapping("/plans/{id}/confirm")
	@PreAuthorize("@permissionService.hasPermission('dispatch:confirm')")
	public ApiResponse<DispatchPlanVO> confirm(@PathVariable Long id,
			@RequestBody(required = false) DispatchConfirmRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		String remark = request == null ? null : request.remark();
		return ApiResponse.success(this.dispatchService.confirm(id, remark, loginUser.id()));
	}

	@PostMapping("/plans/{id}/reject")
	@PreAuthorize("@permissionService.hasPermission('dispatch:confirm')")
	public ApiResponse<DispatchPlanVO> reject(@PathVariable Long id, @Valid @RequestBody DispatchRejectRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.dispatchService.reject(id, request.reason(), loginUser.id()));
	}

	@PostMapping("/plans/{id}/tasks")
	@PreAuthorize("@permissionService.hasPermission('dispatch:task')")
	public ApiResponse<List<DispatchTaskVO>> createTasks(@PathVariable Long id,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.dispatchTaskService.createFromPlan(id, loginUser.id()));
	}

	@GetMapping("/tasks")
	@PreAuthorize("@permissionService.hasPermission('dispatch:view')")
	public ApiResponse<PageResult<DispatchTaskVO>> listTasks(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String status,
			@RequestParam(required = false) Long planId, @RequestParam(required = false) Long vehicleId,
			@RequestParam(required = false) Long assigneeId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
		return ApiResponse.success(this.dispatchTaskService.list(new PageQuery(page, size), status, planId, vehicleId,
				assigneeId, startTime, endTime));
	}

	@GetMapping("/tasks/{id}")
	@PreAuthorize("@permissionService.hasPermission('dispatch:view')")
	public ApiResponse<DispatchTaskVO> taskDetail(@PathVariable Long id) {
		return ApiResponse.success(this.dispatchTaskService.detail(id));
	}

	@PostMapping("/tasks/{id}/assign")
	@PreAuthorize("@permissionService.hasPermission('dispatch:task')")
	public ApiResponse<DispatchTaskVO> assignTask(@PathVariable Long id,
			@Valid @RequestBody DispatchTaskAssignRequest request, @AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.dispatchTaskService.assign(id, request.assigneeId(), loginUser.id()));
	}

	@PostMapping("/tasks/{id}/start")
	@PreAuthorize("@permissionService.hasAnyPermission('dispatch:execute', 'dispatch:task')")
	public ApiResponse<DispatchTaskVO> startTask(@PathVariable Long id, @AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.dispatchTaskService.start(id, loginUser.id()));
	}

	@PostMapping("/tasks/{id}/complete")
	@PreAuthorize("@permissionService.hasAnyPermission('dispatch:execute', 'dispatch:task')")
	public ApiResponse<DispatchTaskVO> completeTask(@PathVariable Long id,
			@Valid @RequestBody(required = false) DispatchTaskActionRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		String remark = request == null ? null : request.resultRemark();
		return ApiResponse.success(this.dispatchTaskService.complete(id, remark, loginUser.id()));
	}

	@PostMapping("/tasks/{id}/fail")
	@PreAuthorize("@permissionService.hasAnyPermission('dispatch:execute', 'dispatch:task')")
	public ApiResponse<DispatchTaskVO> failTask(@PathVariable Long id,
			@Valid @RequestBody DispatchTaskActionRequest request, @AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.dispatchTaskService.fail(id, request.resultRemark(), loginUser.id()));
	}

}
