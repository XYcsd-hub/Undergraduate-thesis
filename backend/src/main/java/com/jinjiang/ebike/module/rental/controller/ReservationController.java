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
import com.jinjiang.ebike.module.rental.dto.ReservationCreateRequest;
import com.jinjiang.ebike.module.rental.dto.ReservationVO;
import com.jinjiang.ebike.module.rental.service.ReservationService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/reservations")
public class ReservationController {

	private final ReservationService reservationService;

	public ReservationController(ReservationService reservationService) {
		this.reservationService = reservationService;
	}

	@PostMapping
	@PreAuthorize("@permissionService.hasPermission('reservation:self')")
	public ApiResponse<ReservationVO> create(@Valid @RequestBody ReservationCreateRequest request,
			@AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.reservationService.create(loginUser.id(), request));
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasAnyPermission('reservation:self', 'reservation:read')")
	public ApiResponse<PageResult<ReservationVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String status,
			@RequestParam(required = false) Long vehicleId, @AuthenticationPrincipal LoginUser loginUser) {
		boolean canReadAll = loginUser.roleCodes().contains("ADMIN")
				|| loginUser.permissions().contains("reservation:read");
		return ApiResponse.success(
				this.reservationService.list(loginUser.id(), canReadAll, new PageQuery(page, size), status, vehicleId));
	}

	@PostMapping("/{id}/cancel")
	@PreAuthorize("@permissionService.hasPermission('reservation:self')")
	public ApiResponse<ReservationVO> cancel(@PathVariable Long id, @AuthenticationPrincipal LoginUser loginUser) {
		return ApiResponse.success(this.reservationService.cancel(loginUser.id(), id));
	}

}
