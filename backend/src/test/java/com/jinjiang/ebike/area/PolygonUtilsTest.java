package com.jinjiang.ebike.area;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.jinjiang.ebike.module.area.dto.GeoPoint;
import com.jinjiang.ebike.module.area.service.PolygonUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PolygonUtilsTest {

	private List<GeoPoint> rect(double lng, double lat, double w, double h) {
		return List.of(point(lng, lat), point(lng + w, lat), point(lng + w, lat + h), point(lng, lat + h));
	}

	private GeoPoint point(double lng, double lat) {
		return new GeoPoint(BigDecimal.valueOf(lng), BigDecimal.valueOf(lat));
	}

	@Test
	void detectsOverlapContainmentAndTouching() {
		List<GeoPoint> first = rect(104.0, 30.0, 0.002, 0.002);
		assertTrue(PolygonUtils.polygonsOverlap(first, rect(104.001, 30.001, 0.002, 0.002)));
		assertTrue(PolygonUtils.polygonsOverlap(first, rect(104.0005, 30.0005, 0.0005, 0.0005)));
		assertTrue(PolygonUtils.polygonsOverlap(first, rect(104.002, 30.0, 0.001, 0.001)));
	}

	@Test
	void disjointPolygonsDoNotOverlap() {
		List<GeoPoint> first = rect(104.0, 30.0, 0.002, 0.002);
		assertFalse(PolygonUtils.polygonsOverlap(first, rect(104.003, 30.0, 0.002, 0.002)));
		assertFalse(PolygonUtils.polygonsOverlap(first, rect(104.0, 30.003, 0.002, 0.002)));
	}

}
