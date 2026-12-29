package com.jinjiang.ebike.common.exception;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.web.RequestContext;

/**
 * Global exception handling with the unified API error envelope.
 *
 * <p>
 * Error messages are built to be specific and actionable: validation failures list every
 * field error, request parsing failures explain which parameter/body is wrong, and the
 * full message is returned to clients instead of a generic code text.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final int MAX_CAUSE_LENGTH = 240;

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException ex) {
		ErrorCode errorCode = ex.getErrorCode();
		if (errorCode.httpStatus() >= 500) {
			log.error("Business exception, requestId={}", RequestContext.currentRequestId(), ex);
		}
		else {
			log.warn("Business exception [{}]: {}", errorCode.code(), ex.getMessage());
		}
		return build(errorCode, ex.getMessage(), ex.getDetails());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
		Map<String, String> details = new LinkedHashMap<>();
		List<String> messages = new ArrayList<>();
		for (FieldError error : ex.getBindingResult().getFieldErrors()) {
			String message = hasText(error.getDefaultMessage()) ? error.getDefaultMessage() : "参数值不合法";
			details.putIfAbsent(error.getField(), message);
			messages.add(error.getField() + "：" + message);
		}
		for (ObjectError error : ex.getBindingResult().getGlobalErrors()) {
			String message = hasText(error.getDefaultMessage()) ? error.getDefaultMessage() : "参数值不合法";
			details.putIfAbsent(error.getObjectName(), message);
			messages.add(error.getObjectName() + "：" + message);
		}
		String fullMessage = messages.isEmpty() ? ErrorCode.VALIDATION_ERROR.message()
				: "参数校验失败：" + String.join("；", messages);
		return build(ErrorCode.VALIDATION_ERROR, fullMessage, details);
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
		Map<String, String> details = new LinkedHashMap<>();
		List<String> messages = new ArrayList<>();
		for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
			String path = violation.getPropertyPath() == null ? "参数" : violation.getPropertyPath().toString();
			String message = hasText(violation.getMessage()) ? violation.getMessage() : "参数值不合法";
			details.putIfAbsent(path, message);
			messages.add(path + "：" + message);
		}
		String fullMessage = messages.isEmpty() ? ErrorCode.VALIDATION_ERROR.message()
				: "参数校验失败：" + String.join("；", messages);
		return build(ErrorCode.VALIDATION_ERROR, fullMessage, details);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiResponse<Void>> handleUnreadableBody(HttpMessageNotReadableException ex) {
		String cause = conciseCause(ex);
		if (cause.contains("Required request body is missing")) {
			cause = "请求体不能为空";
		}
		return build(ErrorCode.VALIDATION_ERROR, "请求体格式错误：" + cause, null);
	}

	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<ApiResponse<Void>> handleMissingParameter(MissingServletRequestParameterException ex) {
		return build(ErrorCode.VALIDATION_ERROR, "缺少必填参数：" + ex.getParameterName(), null);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		String typeName = ex.getRequiredType() == null ? "合法类型" : typeLabel(ex.getRequiredType());
		String value = ex.getValue() == null ? "空值" : String.valueOf(ex.getValue());
		return build(ErrorCode.VALIDATION_ERROR, "参数格式错误：" + ex.getName() + " 的值“" + value + "”无法转换为" + typeName, null);
	}

	@ExceptionHandler({ NoResourceFoundException.class, NoHandlerFoundException.class })
	public ResponseEntity<ApiResponse<Void>> handleNotFound(Exception ex) {
		return build(ErrorCode.NOT_FOUND, "接口或请求的资源不存在", null);
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ApiResponse<Void>> handleUploadTooLarge(MaxUploadSizeExceededException ex) {
		return build(ErrorCode.VALIDATION_ERROR, "上传文件不能超过 5MB", null);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
		String supported = ex.getSupportedHttpMethods() == null ? "" : "，支持的方法：" + ex.getSupportedHttpMethods();
		return build(ErrorCode.VALIDATION_ERROR, "不支持的请求方法：" + ex.getMethod() + supported, null);
	}

	@ExceptionHandler(AuthenticationException.class)
	public ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException ex) {
		return build(ErrorCode.UNAUTHORIZED, "未认证或登录已过期，请重新登录", null);
	}

	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
		return build(ErrorCode.FORBIDDEN, "无权限访问该接口，请确认当前账号角色与权限", null);
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException ex) {
		String cause = conciseCause(ex);
		log.warn("Data integrity violation, requestId={}: {}", RequestContext.currentRequestId(), cause);
		return build(ErrorCode.CONFLICT, "数据冲突或违反唯一约束：" + cause, null);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
		String requestId = RequestContext.currentRequestId();
		log.error("Unhandled exception, requestId={}", requestId, ex);
		return build(ErrorCode.INTERNAL_ERROR,
				"服务内部错误，请稍后重试或联系管理员（请求 ID：" + (requestId == null ? "无" : requestId) + "）", null);
	}

	private String conciseCause(Throwable ex) {
		Throwable current = ex;
		while (current.getCause() != null && current.getCause() != current) {
			current = current.getCause();
		}
		String message = current.getMessage();
		if (!hasText(message)) {
			return "请求内容格式不正确";
		}
		String normalized = message.replaceAll("\\s+", " ").trim();
		return normalized.length() > MAX_CAUSE_LENGTH ? normalized.substring(0, MAX_CAUSE_LENGTH) + "..." : normalized;
	}

	private String typeLabel(Class<?> type) {
		if (type == Long.class || type == long.class || type == Integer.class || type == int.class
				|| type == Short.class || type == short.class) {
			return "整数";
		}
		if (type == Double.class || type == double.class || type == Float.class || type == float.class) {
			return "数字";
		}
		if (type == Boolean.class || type == boolean.class) {
			return "布尔值（true/false）";
		}
		if (type == java.time.LocalDateTime.class) {
			return "日期时间（格式如 2026-12-28T10:00:00）";
		}
		if (type == java.time.LocalDate.class) {
			return "日期（格式如 2026-12-28）";
		}
		return type.getSimpleName();
	}

	private boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

	private ResponseEntity<ApiResponse<Void>> build(ErrorCode errorCode, String message, Object details) {
		return ResponseEntity.status(errorCode.httpStatus()).body(ApiResponse.error(errorCode, message, details));
	}

}
