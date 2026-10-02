package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.Geofence;
import com.campus.ev.service.GeofenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/geofences")
@RequiredArgsConstructor
public class GeofenceController {
    private final GeofenceService geofenceService;

    @GetMapping
    public ApiResponse<List<Geofence>> getAllGeofences() {
        return ApiResponse.success(geofenceService.getAllGeofences());
    }

    @GetMapping("/{id}")
    public ApiResponse<Geofence> getGeofenceById(@PathVariable Long id) {
        return geofenceService.getGeofenceById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("电子围栏不存在"));
    }

    @GetMapping("/type/{type}")
    public ApiResponse<List<Geofence>> getGeofencesByType(@PathVariable String type) {
        Geofence.GeofenceType geofenceType = Geofence.GeofenceType.valueOf(type.toUpperCase());
        return ApiResponse.success(geofenceService.getGeofencesByType(geofenceType));
    }

    @GetMapping("/search")
    public ApiResponse<List<Geofence>> searchGeofences(@RequestParam String name) {
        return ApiResponse.success(geofenceService.searchGeofences(name));
    }

    @GetMapping("/check-point")
    public ApiResponse<List<Geofence>> checkPointGeofences(
            @RequestParam Double latitude,
            @RequestParam Double longitude) {
        return ApiResponse.success(geofenceService.checkPointGeofences(latitude, longitude));
    }

    @GetMapping("/parking-violation")
    public ApiResponse<String> checkParkingViolation(
            @RequestParam Double latitude,
            @RequestParam Double longitude) {
        Geofence.GeofenceType violation = geofenceService.checkParkingViolation(latitude, longitude);
        if (violation != null) {
            return ApiResponse.success("检测到违规停车", violation.name());
        }
        return ApiResponse.success("未检测到违规停车", "NONE");
    }

    @GetMapping("/{id}/statistics")
    public ApiResponse<Map<String, Object>> getGeofenceStatistics(@PathVariable Long id) {
        return ApiResponse.success(geofenceService.getGeofenceStatistics(id));
    }

    @PostMapping
    public ApiResponse<Geofence> createGeofence(@RequestBody Geofence geofence) {
        return ApiResponse.success("电子围栏创建成功", geofenceService.createGeofence(geofence));
    }

    @PutMapping("/{id}")
    public ApiResponse<Geofence> updateGeofence(@PathVariable Long id, @RequestBody Geofence geofence) {
        return ApiResponse.success("电子围栏更新成功", geofenceService.updateGeofence(id, geofence));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteGeofence(@PathVariable Long id) {
        geofenceService.deleteGeofence(id);
        return ApiResponse.success("电子围栏删除成功", null);
    }
}