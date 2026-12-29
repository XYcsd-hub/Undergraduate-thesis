package com.jinjiang.ebike.module.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.auth.dto.CurrentUserResponse;
import com.jinjiang.ebike.module.auth.dto.LoginRequest;
import com.jinjiang.ebike.module.auth.dto.LoginResponse;
import com.jinjiang.ebike.module.auth.dto.RegisterRequest;
import com.jinjiang.ebike.module.auth.dto.UserVO;
import com.jinjiang.ebike.module.auth.service.AuthService;
import com.jinjiang.ebike.security.LoginUser;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/auth")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/login")
	public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request,
			HttpServletRequest servletRequest) {
		return ApiResponse.success(this.authService.login(request, servletRequest.getRemoteAddr()));
	}

	@PostMapping("/register")
	public ApiResponse<UserVO> register(@Valid @RequestBody RegisterRequest request) {
		return ApiResponse.success(this.authService.register(request));
	}

	@PostMapping("/logout")
	public ApiResponse<Void> logout() {
		// ADR-007: stateless JWT; logout is completed by the client discarding the token.
		return ApiResponse.success(null);
	}

	@GetMapping("/me")
	public ApiResponse<CurrentUserResponse> me(@AuthenticationPrincipal LoginUser loginUser) {
		if (loginUser == null) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.message());
		}
		return ApiResponse.success(this.authService.toCurrentUser(loginUser));
	}

}
