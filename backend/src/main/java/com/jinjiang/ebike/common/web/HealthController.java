package com.jinjiang.ebike.common.web;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.response.ApiResponse;

/**
 * Lightweight unauthenticated health endpoint for startup checks.
 */
@RestController
@RequestMapping(ApiPaths.API_V1)
public class HealthController {

	@GetMapping("/health")
	public ApiResponse<Map<String, Object>> health() {
		Map<String, Object> status = new LinkedHashMap<>();
		status.put("status", "UP");
		status.put("application", "campus-ebike-backend");
		status.put("timestamp", Instant.now().toString());
		return ApiResponse.success(status);
	}

}
