package com.jinjiang.ebike.common.response;

import java.util.List;

/**
 * Page response data: {list, total, page, size}.
 */
public record PageResult<T>(List<T> list, long total, int page, int size) {

	public static <T> PageResult<T> of(List<T> list, long total, PageQuery query) {
		return new PageResult<>(List.copyOf(list), total, query.page(), query.size());
	}

}
