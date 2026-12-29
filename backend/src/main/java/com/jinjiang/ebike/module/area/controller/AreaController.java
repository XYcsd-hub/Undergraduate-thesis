package com.jinjiang.ebike.module.area.controller;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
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
import com.jinjiang.ebike.module.area.dto.AreaSaveRequest;
import com.jinjiang.ebike.module.area.dto.AreaStatusRequest;
import com.jinjiang.ebike.module.area.dto.AreaVO;
import com.jinjiang.ebike.module.area.service.AreaService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/areas")
public class AreaController {

	private final AreaService areaService;

	public AreaController(AreaService areaService) {
		this.areaService = areaService;
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('area:read')")
	public ApiResponse<PageResult<AreaVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String areaType,
			@RequestParam(required = false) Integer status, @RequestParam(required = false) String keyword) {
		return ApiResponse.success(this.areaService.list(new PageQuery(page, size), areaType, status, keyword));
	}

	@GetMapping("/map")
	@PreAuthorize("@permissionService.hasPermission('area:read')")
	public ApiResponse<Map<String, List<AreaVO>>> map(@RequestParam(required = false) String areaType) {
		return ApiResponse.success(Map.of("areas", this.areaService.listActiveForMap(areaType)));
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('area:manage')")
	public ApiResponse<AreaVO> create(@Valid @RequestBody AreaSaveRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.areaService.create(request, loginUser.id()));
	}

	@PutMapping("/{id}")
	@PreAuthorize("@permissionService.hasPermission('area:manage')")
	public ApiResponse<AreaVO> update(@PathVariable Long id, @Valid @RequestBody AreaSaveRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.areaService.update(id, request, loginUser.id()));
	}

	@PutMapping("/{id}/status")
	@PreAuthorize("@permissionService.hasPermission('area:manage')")
	public ApiResponse<AreaVO> updateStatus(@PathVariable Long id, @Valid @RequestBody AreaStatusRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.areaService.updateStatus(id, request.status(), loginUser.id()));
	}

}
