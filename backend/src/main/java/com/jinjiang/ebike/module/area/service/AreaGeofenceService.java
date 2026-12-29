package com.jinjiang.ebike.module.area.service;

import java.math.BigDecimal;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.jinjiang.ebike.module.area.dto.GeoPoint;
import com.jinjiang.ebike.module.area.entity.BizArea;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;

/**
 * Server-side GCJ-02 polygon containment with a configurable edge tolerance.
 */
@Service
public class AreaGeofenceService {

	private final BizAreaMapper areaMapper;

	private final AreaService areaService;

	private final double toleranceMeters;

	public AreaGeofenceService(BizAreaMapper areaMapper, AreaService areaService,
			@Value("${app.geofence.tolerance-meters:20}") double toleranceMeters) {
		this.areaMapper = areaMapper;
		this.areaService = areaService;
		this.toleranceMeters = toleranceMeters;
	}

	public Long findContainingAreaId(BigDecimal longitude, BigDecimal latitude, List<String> areaTypesInPriorityOrder) {
		if (longitude == null || latitude == null || areaTypesInPriorityOrder == null) {
			return null;
		}
		for (String areaType : areaTypesInPriorityOrder) {
			QueryWrapper<BizArea> query = new QueryWrapper<>();
			query.eq("status", 1).eq("area_type", areaType).orderByAsc("sort_order").orderByAsc("id");
			for (BizArea area : this.areaMapper.selectList(query)) {
				List<GeoPoint> boundary = this.areaService.parseBoundary(area.getBoundaryJson());
				boolean contains = "NO_PARKING".equals(areaType)
						? insidePolygon(boundary, longitude.doubleValue(), latitude.doubleValue())
						: containsOrNear(boundary, longitude.doubleValue(), latitude.doubleValue());
				if (contains) {
					return area.getId();
				}
			}
		}
		return null;
	}

	public boolean containsOrNear(List<GeoPoint> boundary, double longitude, double latitude) {
		if (boundary == null || boundary.size() < 3) {
			return false;
		}
		if (insidePolygon(boundary, longitude, latitude)) {
			return true;
		}
		if (this.toleranceMeters <= 0) {
			return false;
		}
		for (int i = 0, j = boundary.size() - 1; i < boundary.size(); j = i++) {
			GeoPoint a = boundary.get(j);
			GeoPoint b = boundary.get(i);
			if (distanceToSegmentMeters(longitude, latitude, a, b) <= this.toleranceMeters) {
				return true;
			}
		}
		return false;
	}

	private boolean insidePolygon(List<GeoPoint> polygon, double x, double y) {
		return PolygonUtils.insidePolygon(polygon, x, y);
	}

	private double distanceToSegmentMeters(double longitude, double latitude, GeoPoint a, GeoPoint b) {
		double metersPerLng = 111_320.0 * Math.cos(Math.toRadians(latitude));
		double metersPerLat = 110_540.0;
		double px = 0;
		double py = 0;
		double ax = (a.lng().doubleValue() - longitude) * metersPerLng;
		double ay = (a.lat().doubleValue() - latitude) * metersPerLat;
		double bx = (b.lng().doubleValue() - longitude) * metersPerLng;
		double by = (b.lat().doubleValue() - latitude) * metersPerLat;
		double dx = bx - ax;
		double dy = by - ay;
		double lengthSquared = dx * dx + dy * dy;
		double t = lengthSquared == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / lengthSquared));
		double closestX = ax + t * dx;
		double closestY = ay + t * dy;
		return Math.hypot(px - closestX, py - closestY);
	}

}
