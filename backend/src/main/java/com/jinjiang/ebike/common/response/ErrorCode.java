package com.jinjiang.ebike.common.response;

/**
 * Business error codes agreed in docs/api.md.
 */
public enum ErrorCode {

	SUCCESS(0, 200, "ok"), VALIDATION_ERROR(40001, 400, "参数校验失败"), UNAUTHORIZED(40101, 401, "未认证或令牌无效"),
	FORBIDDEN(40301, 403, "无权限访问"), NOT_FOUND(40401, 404, "资源不存在"), CONFLICT(40901, 409, "资源被占用或发生冲突"),
	INVALID_STATE(40902, 409, "状态流转不允许"), BUSINESS_RULE_VIOLATION(42201, 422, "业务规则不满足"),
	TOO_MANY_REQUESTS(42901, 429, "请求过于频繁，请稍后再试"), INTERNAL_ERROR(50000, 500, "服务内部错误");

	private final int code;

	private final int httpStatus;

	private final String message;

	ErrorCode(int code, int httpStatus, String message) {
		this.code = code;
		this.httpStatus = httpStatus;
		this.message = message;
	}

	public int code() {
		return this.code;
	}

	public int httpStatus() {
		return this.httpStatus;
	}

	public String message() {
		return this.message;
	}

}
