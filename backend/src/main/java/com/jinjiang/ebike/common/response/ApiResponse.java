package com.jinjiang.ebike.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.jinjiang.ebike.common.web.RequestContext;

/**
 * Unified API envelope: {code, message, data, requestId, details?}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(int code, String message, T data, String requestId, Object details) {

	public static <T> ApiResponse<T> success(T data) {
		return new ApiResponse<>(ErrorCode.SUCCESS.code(), "ok", data, RequestContext.currentRequestId(), null);
	}

	public static <T> ApiResponse<T> error(ErrorCode errorCode, String message) {
		return error(errorCode, message, null);
	}

	public static <T> ApiResponse<T> error(ErrorCode errorCode, String message, Object details) {
		String resolvedMessage = (message == null || message.isBlank()) ? errorCode.message() : message;
		return new ApiResponse<>(errorCode.code(), resolvedMessage, null, RequestContext.currentRequestId(), details);
	}

}
