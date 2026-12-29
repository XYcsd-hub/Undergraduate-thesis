import { describe, expect, it } from 'vitest'

import {
  DEFAULT_CAMPUS_MAP_CONFIG,
  buildCampusMaskPath,
  isInCampusBounds,
  resolveCampusMapConfig,
} from '@/utils/campusMap'

describe('campusMap', () => {
  it('uses the Jinjiang College campus view by default and rejects out-of-campus points', () => {
    const config = DEFAULT_CAMPUS_MAP_CONFIG
    expect(isInCampusBounds(config.center[0], config.center[1], config.bounds)).toBe(true)
    expect(isInCampusBounds(103.8706, 30.2178, config.bounds)).toBe(true)
    expect(isInCampusBounds(104.08, 30.55, config.bounds)).toBe(false)
    expect(isInCampusBounds(116.4, 39.9, config.bounds)).toBe(false)
    // Streets immediately outside the campus footprint are excluded.
    expect(isInCampusBounds(103.863, 30.2178, config.bounds)).toBe(false)
    expect(isInCampusBounds(103.878, 30.2178, config.bounds)).toBe(false)
    expect(isInCampusBounds(103.8706, 30.21, config.bounds)).toBe(false)
  })

  it('accepts environment overrides and clamps zoom into the allowed range', () => {
    const config = resolveCampusMapConfig({
      VITE_AMAP_CENTER_LNG: '103.871',
      VITE_AMAP_CENTER_LAT: '30.219',
      VITE_AMAP_DEFAULT_ZOOM: '20',
      VITE_AMAP_MIN_ZOOM: '14',
      VITE_AMAP_MAX_ZOOM: '18',
      VITE_AMAP_BOUNDS_SW_LNG: '103.86',
      VITE_AMAP_BOUNDS_SW_LAT: '30.205',
      VITE_AMAP_BOUNDS_NE_LNG: '103.885',
      VITE_AMAP_BOUNDS_NE_LAT: '30.23',
    })
    expect(config.center).toEqual([103.871, 30.219])
    expect(config.bounds.southWest).toEqual([103.86, 30.205])
    expect(config.bounds.northEast).toEqual([103.885, 30.23])
    expect(config.zoom).toBe(18)
    expect(config.minZoom).toBe(14)
    expect(config.maxZoom).toBe(18)
  })

  it('falls back to campus defaults when environment values are invalid', () => {
    const config = resolveCampusMapConfig({
      VITE_AMAP_CENTER_LNG: 'abc',
      VITE_AMAP_CENTER_LAT: '30.2178',
      VITE_AMAP_DEFAULT_ZOOM: '16',
      VITE_AMAP_MIN_ZOOM: '19',
      VITE_AMAP_MAX_ZOOM: '18',
      VITE_AMAP_BOUNDS_SW_LNG: '103.9',
      VITE_AMAP_BOUNDS_SW_LAT: '30.3',
      VITE_AMAP_BOUNDS_NE_LNG: '103.8',
      VITE_AMAP_BOUNDS_NE_LAT: '30.2',
    })
    expect(config).toEqual(DEFAULT_CAMPUS_MAP_CONFIG)
  })

  it('builds a campus mask polygon whose hole is the campus bounds', () => {
    const bounds = DEFAULT_CAMPUS_MAP_CONFIG.bounds
    const path = buildCampusMaskPath(bounds)
    expect(path).toHaveLength(2)
    const [outer, inner] = path
    expect(inner).toEqual([
      [bounds.southWest[0], bounds.southWest[1]],
      [bounds.northEast[0], bounds.southWest[1]],
      [bounds.northEast[0], bounds.northEast[1]],
      [bounds.southWest[0], bounds.northEast[1]],
      [bounds.southWest[0], bounds.southWest[1]],
    ])
    for (const [lng, lat] of outer ?? []) {
      expect(lng < bounds.southWest[0] || lng > bounds.northEast[0]).toBe(true)
      expect(lat < bounds.southWest[1] || lat > bounds.northEast[1]).toBe(true)
    }
  })
})
