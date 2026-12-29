package com.jinjiang.ebike.common;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.common.web.RequestContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CommonResponseTest {

	@AfterEach
	void clearMdc() {
		MDC.clear();
	}

	@Test
	void apiResponseCarriesRequestIdAndErrorCodeStatuses() {
		MDC.put(RequestContext.REQUEST_ID, "unit-request-1");
		ApiResponse<String> success = ApiResponse.success("ok-data");
		assertEquals(0, success.code());
		assertEquals("ok-data", success.data());
		assertEquals("unit-request-1", success.requestId());
		assertNull(success.details());

		ApiResponse<Void> error = ApiResponse.error(ErrorCode.UNAUTHORIZED, null);
		assertEquals(40101, error.code());
		assertEquals(401, ErrorCode.UNAUTHORIZED.httpStatus());
		assertEquals(ErrorCode.UNAUTHORIZED.message(), error.message());
		assertNull(error.data());
	}

	@Test
	void pageQueryNormalizesBoundsAndPageResultCopiesList() {
		PageQuery defaults = new PageQuery(0, 0);
		assertEquals(1, defaults.page());
		assertEquals(20, defaults.size());
		assertEquals(0L, defaults.offset());

		PageQuery capped = new PageQuery(3, 500);
		assertEquals(3, capped.page());
		assertEquals(100, capped.size());
		assertEquals(200L, capped.offset());

		PageResult<String> page = PageResult.of(List.of("a", "b"), 12L, capped);
		assertEquals(12L, page.total());
		assertEquals(3, page.page());
		assertEquals(100, page.size());
		assertEquals(List.of("a", "b"), page.list());
	}

}
