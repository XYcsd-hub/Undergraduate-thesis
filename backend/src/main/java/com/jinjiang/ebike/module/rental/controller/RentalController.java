package com.jinjiang.ebike.module.rental.controller;

import jakarta.validation.Valid;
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
import com.jinjiang.ebike.module.rental.dto.RentalCreateRequest;
import com.jinjiang.ebike.module.rental.dto.RentalFinishRequest;
import com.jinjiang.ebike.module.rental.dto.RentalFinishVO;
import com.jinjiang.ebike.module.rental.dto.RentalVO;
import com.jinjiang.ebike.module.rental.service.RentalService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/rentals")
public class RentalController {

	private final RentalService rentalService;

	public RentalController(RentalService rentalService) {
		this.rentalService = rentalService;
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('rental:self')")
	public ApiResponse<RentalVO> start(@Valid @RequestBody RentalCreateRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.rentalService.start(loginUser.id(), request));
	}

	@PostMapping("/{id}/finish")
	@PreAuthorize("@permissionService.hasPermission('rental:self')")
	public ApiResponse<RentalFinishVO> finish(@PathVariable Long id, @Valid @RequestBody RentalFinishRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.rentalService.finish(loginUser.id(), id, request));
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasAnyPermission('rental:self', 'rental:read')")
	public ApiResponse<PageResult<RentalVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String status,
			@RequestParam(required = false) Long vehicleId, @AuthenticationPrincipal LoginUser loginUser) {
		boolean canReadAll = loginUser.roleCodes().contains("ADMIN") || loginUser.permissions().contains("rental:read");
		return ApiResponse
			.success(this.rentalService.list(loginUser.id(), canReadAll, new PageQuery(page, size), status, vehicleId));
	}

}
