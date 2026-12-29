package com.jinjiang.ebike.module.area.service;

import java.util.List;

import com.jinjiang.ebike.module.area.dto.GeoPoint;

/**
 * Planar polygon helpers used by geofence containment and overlap validation (Q-08,
 * ADR-012). Coordinates are GCJ-02 and campus-scale polygons are treated as planar.
 */
public final class PolygonUtils {

	private static final double EPSILON = 1e-12;

	private PolygonUtils() {
	}

	public static boolean insidePolygon(List<GeoPoint> polygon, double x, double y) {
		boolean inside = false;
		for (int i = 0, j = polygon.size() - 1; i < polygon.size(); j = i++) {
			double xi = polygon.get(i).lng().doubleValue();
			double yi = polygon.get(i).lat().doubleValue();
			double xj = polygon.get(j).lng().doubleValue();
			double yj = polygon.get(j).lat().doubleValue();
			boolean intersects = ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi);
			if (intersects) {
				inside = !inside;
			}
		}
		return inside;
	}

	public static boolean polygonsOverlap(List<GeoPoint> first, List<GeoPoint> second) {
		if (first == null || second == null || first.size() < 3 || second.size() < 3) {
			return false;
		}
		for (int i = 0; i < first.size(); i++) {
			GeoPoint a1 = first.get(i);
			GeoPoint a2 = first.get((i + 1) % first.size());
			for (int j = 0; j < second.size(); j++) {
				GeoPoint b1 = second.get(j);
				GeoPoint b2 = second.get((j + 1) % second.size());
				if (segmentsIntersect(a1, a2, b1, b2)) {
					return true;
				}
			}
		}
		GeoPoint firstVertex = first.get(0);
		if (insidePolygonOrBoundary(second, firstVertex.lng().doubleValue(), firstVertex.lat().doubleValue())) {
			return true;
		}
		GeoPoint secondVertex = second.get(0);
		return insidePolygonOrBoundary(first, secondVertex.lng().doubleValue(), secondVertex.lat().doubleValue());
	}

	private static boolean insidePolygonOrBoundary(List<GeoPoint> polygon, double x, double y) {
		if (insidePolygon(polygon, x, y)) {
			return true;
		}
		for (int i = 0; i < polygon.size(); i++) {
			GeoPoint a = polygon.get(i);
			GeoPoint b = polygon.get((i + 1) % polygon.size());
			if (pointOnSegment(x, y, a, b)) {
				return true;
			}
		}
		return false;
	}

	private static boolean segmentsIntersect(GeoPoint a1, GeoPoint a2, GeoPoint b1, GeoPoint b2) {
		double x1 = a1.lng().doubleValue();
		double y1 = a1.lat().doubleValue();
		double x2 = a2.lng().doubleValue();
		double y2 = a2.lat().doubleValue();
		double x3 = b1.lng().doubleValue();
		double y3 = b1.lat().doubleValue();
		double x4 = b2.lng().doubleValue();
		double y4 = b2.lat().doubleValue();
		double d1 = cross(x3, y3, x4, y4, x1, y1);
		double d2 = cross(x3, y3, x4, y4, x2, y2);
		double d3 = cross(x1, y1, x2, y2, x3, y3);
		double d4 = cross(x1, y1, x2, y2, x4, y4);
		if (((d1 > EPSILON && d2 < -EPSILON) || (d1 < -EPSILON && d2 > EPSILON))
				&& ((d3 > EPSILON && d4 < -EPSILON) || (d3 < -EPSILON && d4 > EPSILON))) {
			return true;
		}
		if (Math.abs(d1) <= EPSILON && pointOnSegment(x1, y1, b1, b2)) {
			return true;
		}
		if (Math.abs(d2) <= EPSILON && pointOnSegment(x2, y2, b1, b2)) {
			return true;
		}
		if (Math.abs(d3) <= EPSILON && pointOnSegment(x3, y3, a1, a2)) {
			return true;
		}
		return Math.abs(d4) <= EPSILON && pointOnSegment(x4, y4, a1, a2);
	}

	private static double cross(double ax, double ay, double bx, double by, double px, double py) {
		return (bx - ax) * (py - ay) - (by - ay) * (px - ax);
	}

	private static boolean pointOnSegment(double x, double y, GeoPoint a, GeoPoint b) {
		double ax = a.lng().doubleValue();
		double ay = a.lat().doubleValue();
		double bx = b.lng().doubleValue();
		double by = b.lat().doubleValue();
		double cross = (bx - ax) * (y - ay) - (by - ay) * (x - ax);
		if (Math.abs(cross) > EPSILON) {
			return false;
		}
		double dot = (x - ax) * (bx - ax) + (y - ay) * (by - ay);
		if (dot < -EPSILON) {
			return false;
		}
		double lengthSquared = (bx - ax) * (bx - ax) + (by - ay) * (by - ay);
		return dot <= lengthSquared + EPSILON;
	}

}
