package com.jinjiang.ebike.common.response;

/**
 * Normalized pagination query (1-based page, size capped at 100).
 */
public record PageQuery(int page, int size) {

	public static final int DEFAULT_PAGE = 1;

	public static final int DEFAULT_SIZE = 20;

	public static final int MAX_SIZE = 100;

	public PageQuery {
		if (page < 1) {
			page = DEFAULT_PAGE;
		}
		if (size < 1) {
			size = DEFAULT_SIZE;
		}
		if (size > MAX_SIZE) {
			size = MAX_SIZE;
		}
	}

	public long offset() {
		return (long) (page - 1) * size;
	}

}
