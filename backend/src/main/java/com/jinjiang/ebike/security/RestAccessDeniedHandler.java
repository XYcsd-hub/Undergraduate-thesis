package com.jinjiang.ebike.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.ErrorCode;

import tools.jackson.databind.ObjectMapper;

/**
 * Returns the unified 40301 error body for authenticated users lacking permission.
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

	private final ObjectMapper objectMapper;

	public RestAccessDeniedHandler(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	@Override
	public void handle(HttpServletRequest request, HttpServletResponse response,
			AccessDeniedException accessDeniedException) throws IOException, ServletException {
		response.setStatus(ErrorCode.FORBIDDEN.httpStatus());
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter()
			.write(this.objectMapper
				.writeValueAsString(ApiResponse.error(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.message())));
	}

}
