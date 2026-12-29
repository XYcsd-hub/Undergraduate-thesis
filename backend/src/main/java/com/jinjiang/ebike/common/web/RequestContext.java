package com.jinjiang.ebike.common.web;

import org.slf4j.MDC;

/**
 * Access to request-scoped logging context.
 */
public final class RequestContext {

	public static final String REQUEST_ID = "requestId";

	public static final String USER_ID = "userId";

	private RequestContext() {
	}

	public static String currentRequestId() {
		String requestId = MDC.get(REQUEST_ID);
		return requestId == null ? "-" : requestId;
	}

}
