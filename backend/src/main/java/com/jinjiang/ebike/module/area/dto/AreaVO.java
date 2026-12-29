package com.jinjiang.ebike.module.area.dto;

import java.math.BigDecimal;
import java.util.List;

public record AreaVO(Long id, String name, String areaType, List<GeoPoint> boundary, BigDecimal centerLng,
		BigDecimal centerLat, Integer capacity, Integer status, Integer sortOrder) {
}
