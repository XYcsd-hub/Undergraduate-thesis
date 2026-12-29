export interface CampusMapBounds {
  southWest: [number, number]
  northEast: [number, number]
}

export interface CampusMapConfig {
  center: [number, number]
  zoom: number
  minZoom: number
  maxZoom: number
  bounds: CampusMapBounds
}

/**
 * Default campus view for 四川大学锦江学院 (GCJ-02).
 * Tightened to the campus footprint so the viewport and mask stay inside the school;
 * values can still be overridden through VITE_AMAP_* variables.
 */
export const DEFAULT_CAMPUS_MAP_CONFIG: CampusMapConfig = {
  center: [103.8706, 30.2178],
  zoom: 16,
  minZoom: 16,
  maxZoom: 18,
  bounds: {
    southWest: [103.866, 30.2125],
    northEast: [103.8755, 30.2225],
  },
}

function numberOr(value: string | undefined, fallback: number): number {
  if (value === undefined || value.trim() === '') {
    return fallback
  }
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

export function resolveCampusMapConfig(env: Record<string, string | undefined>): CampusMapConfig {
  let bounds: CampusMapBounds = {
    southWest: [
      numberOr(env.VITE_AMAP_BOUNDS_SW_LNG, DEFAULT_CAMPUS_MAP_CONFIG.bounds.southWest[0]),
      numberOr(env.VITE_AMAP_BOUNDS_SW_LAT, DEFAULT_CAMPUS_MAP_CONFIG.bounds.southWest[1]),
    ],
    northEast: [
      numberOr(env.VITE_AMAP_BOUNDS_NE_LNG, DEFAULT_CAMPUS_MAP_CONFIG.bounds.northEast[0]),
      numberOr(env.VITE_AMAP_BOUNDS_NE_LAT, DEFAULT_CAMPUS_MAP_CONFIG.bounds.northEast[1]),
    ],
  }
  if (bounds.southWest[0] >= bounds.northEast[0] || bounds.southWest[1] >= bounds.northEast[1]) {
    bounds = DEFAULT_CAMPUS_MAP_CONFIG.bounds
  }

  let center: [number, number] = [
    numberOr(env.VITE_AMAP_CENTER_LNG, DEFAULT_CAMPUS_MAP_CONFIG.center[0]),
    numberOr(env.VITE_AMAP_CENTER_LAT, DEFAULT_CAMPUS_MAP_CONFIG.center[1]),
  ]
  if (!isInCampusBounds(center[0], center[1], bounds)) {
    center = DEFAULT_CAMPUS_MAP_CONFIG.center
  }

  const minZoom = numberOr(env.VITE_AMAP_MIN_ZOOM, DEFAULT_CAMPUS_MAP_CONFIG.minZoom)
  const maxZoom = numberOr(env.VITE_AMAP_MAX_ZOOM, DEFAULT_CAMPUS_MAP_CONFIG.maxZoom)
  let zoom = numberOr(env.VITE_AMAP_DEFAULT_ZOOM, DEFAULT_CAMPUS_MAP_CONFIG.zoom)
  if (minZoom <= 0 || minZoom > maxZoom) {
    return {
      center,
      zoom: DEFAULT_CAMPUS_MAP_CONFIG.zoom,
      minZoom: DEFAULT_CAMPUS_MAP_CONFIG.minZoom,
      maxZoom: DEFAULT_CAMPUS_MAP_CONFIG.maxZoom,
      bounds,
    }
  }
  zoom = Math.min(Math.max(zoom, minZoom), maxZoom)

  return { center, zoom, minZoom, maxZoom, bounds }
}

export function isInCampusBounds(
  lng: number,
  lat: number,
  bounds: CampusMapBounds = DEFAULT_CAMPUS_MAP_CONFIG.bounds,
): boolean {
  return (
    Number.isFinite(lng) &&
    Number.isFinite(lat) &&
    lng >= bounds.southWest[0] &&
    lng <= bounds.northEast[0] &&
    lat >= bounds.southWest[1] &&
    lat <= bounds.northEast[1]
  )
}

export type LngLatTuple = [number, number]

/**
 * Builds a polygon with a hole ([outerRing, innerRing]) for AMap.Polygon. The outer
 * ring covers the surrounding area with an opaque fill and the inner ring is the campus
 * bounds, so streets and places outside the campus are not displayed.
 */
export function buildCampusMaskPath(
  bounds: CampusMapBounds = DEFAULT_CAMPUS_MAP_CONFIG.bounds,
  marginDegrees = 1,
): LngLatTuple[][] {
  const [swLng, swLat] = bounds.southWest
  const [neLng, neLat] = bounds.northEast
  const outer: LngLatTuple[] = [
    [swLng - marginDegrees, swLat - marginDegrees],
    [swLng - marginDegrees, neLat + marginDegrees],
    [neLng + marginDegrees, neLat + marginDegrees],
    [neLng + marginDegrees, swLat - marginDegrees],
    [swLng - marginDegrees, swLat - marginDegrees],
  ]
  const inner: LngLatTuple[] = [
    [swLng, swLat],
    [neLng, swLat],
    [neLng, neLat],
    [swLng, neLat],
    [swLng, swLat],
  ]
  return [outer, inner]
}

export function campusBoundaryRing(
  bounds: CampusMapBounds = DEFAULT_CAMPUS_MAP_CONFIG.bounds,
): LngLatTuple[] {
  return buildCampusMaskPath(bounds)[1] ?? []
}
