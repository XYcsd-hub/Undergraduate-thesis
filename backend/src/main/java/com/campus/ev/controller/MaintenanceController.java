package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.MaintenanceRecord;
import com.campus.ev.service.MaintenanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/maintenance")
@RequiredArgsConstructor
public class MaintenanceController {
    private final MaintenanceService maintenanceService;

    @GetMapping
    public ApiResponse<List<MaintenanceRecord>> getAllMaintenanceRecords() {
        return ApiResponse.success(maintenanceService.getAllMaintenanceRecords());
    }

    @GetMapping("/{id}")
    public ApiResponse<MaintenanceRecord> getMaintenanceRecordById(@PathVariable Long id) {
        return maintenanceService.getMaintenanceRecordById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("维保记录不存在"));
    }

    @GetMapping("/vehicle/{vehicleId}")
    public ApiResponse<List<MaintenanceRecord>> getMaintenanceRecordsByVehicle(@PathVariable Long vehicleId) {
        return ApiResponse.success(maintenanceService.getMaintenanceRecordsByVehicle(vehicleId));
    }

    @GetMapping("/type/{type}")
    public ApiResponse<List<MaintenanceRecord>> getMaintenanceRecordsByType(@PathVariable String type) {
        MaintenanceRecord.MaintenanceType maintenanceType =
                MaintenanceRecord.MaintenanceType.valueOf(type.toUpperCase());
        return ApiResponse.success(maintenanceService.getMaintenanceRecordsByType(maintenanceType));
    }

    @GetMapping("/date-range")
    public ApiResponse<List<MaintenanceRecord>> getMaintenanceRecordsByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ApiResponse.success(maintenanceService.getMaintenanceRecordsByDateRange(start, end));
    }

    @GetMapping("/upcoming")
    public ApiResponse<List<MaintenanceRecord>> getUpcomingMaintenance() {
        return ApiResponse.success(maintenanceService.getUpcomingMaintenance());
    }

    @PostMapping
    public ApiResponse<MaintenanceRecord> createMaintenanceRecord(@RequestBody MaintenanceRecord record) {
        return ApiResponse.success("维保记录创建成功", maintenanceService.createMaintenanceRecord(record));
    }

    @PutMapping("/{id}")
    public ApiResponse<MaintenanceRecord> updateMaintenanceRecord(
            @PathVariable Long id,
            @RequestBody MaintenanceRecord record) {
        return ApiResponse.success("维保记录更新成功", maintenanceService.updateMaintenanceRecord(id, record));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteMaintenanceRecord(@PathVariable Long id) {
        maintenanceService.deleteMaintenanceRecord(id);
        return ApiResponse.success("维保记录删除成功", null);
    }

    @PostMapping("/schedule")
    public ApiResponse<MaintenanceRecord> scheduleMaintenance(
            @RequestParam Long vehicleId,
            @RequestParam String type,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime scheduledDate,
            @RequestParam(required = false) String description) {
        MaintenanceRecord.MaintenanceType maintenanceType =
                MaintenanceRecord.MaintenanceType.valueOf(type.toUpperCase());
        return ApiResponse.success("维保已安排", maintenanceService.scheduleMaintenance(
                vehicleId, maintenanceType, scheduledDate, description));
    }
}