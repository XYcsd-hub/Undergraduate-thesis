package com.jinjiang.ebike.common.exception;

import com.jinjiang.ebike.common.response.ErrorCode;

/**
 * Business exception mapped to an agreed error code and HTTP status.
 */
public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	private final Object details;

	public BusinessException(ErrorCode errorCode) {
		this(errorCode, errorCode.message(), null);
	}

	public BusinessException(ErrorCode errorCode, String message) {
		this(errorCode, message, null);
	}

	public BusinessException(ErrorCode errorCode, String message, Object details) {
		super(message);
		this.errorCode = errorCode;
		this.details = details;
	}

	public ErrorCode getErrorCode() {
		return this.errorCode;
	}

	public Object getDetails() {
		return this.details;
	}

}
