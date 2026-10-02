package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.StatusChangeLog;
import com.campus.ev.entity.Vehicle;
import com.campus.ev.service.VehicleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/vehicles")
@RequiredArgsConstructor
public class VehicleController {
    private final VehicleService vehicleService;

    @GetMapping
    public ApiResponse<List<Vehicle>> getAllVehicles() {
        return ApiResponse.success(vehicleService.getAllVehicles());
    }

    @GetMapping("/{id}")
    public ApiResponse<Vehicle> getVehicleById(@PathVariable Long id) {
        return vehicleService.getVehicleById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("车辆不存在"));
    }

    @GetMapping("/number/{vehicleNumber}")
    public ApiResponse<Vehicle> getVehicleByNumber(@PathVariable String vehicleNumber) {
        return vehicleService.getVehicleByNumber(vehicleNumber)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("车辆不存在"));
    }

    @GetMapping("/status/{status}")
    public ApiResponse<List<Vehicle>> getVehiclesByStatus(@PathVariable String status) {
        Vehicle.VehicleStatus vehicleStatus = Vehicle.VehicleStatus.valueOf(status.toUpperCase());
        return ApiResponse.success(vehicleService.getVehiclesByStatus(vehicleStatus));
    }

    @GetMapping("/area/{area}")
    public ApiResponse<List<Vehicle>> getVehiclesByArea(@PathVariable String area) {
        return ApiResponse.success(vehicleService.getVehiclesByArea(area));
    }

    @GetMapping("/low-battery")
    public ApiResponse<List<Vehicle>> getLowBatteryVehicles(@RequestParam(defaultValue = "20") Integer level) {
        return ApiResponse.success(vehicleService.getLowBatteryVehicles(level));
    }

    @GetMapping("/statistics")
    public ApiResponse<Map<String, Long>> getVehicleStatistics() {
        return ApiResponse.success(vehicleService.getVehicleStatistics());
    }

    @GetMapping("/{id}/history")
    public ApiResponse<List<StatusChangeLog>> getStatusChangeHistory(@PathVariable Long id) {
        return ApiResponse.success(vehicleService.getStatusChangeHistory(id));
    }

    @GetMapping("/history/{vehicleNumber}")
    public ApiResponse<List<StatusChangeLog>> getStatusChangeHistoryByVehicleNumber(
            @PathVariable String vehicleNumber) {
        return ApiResponse.success(vehicleService.getStatusChangeHistoryByVehicleNumber(vehicleNumber));
    }

    @PostMapping
    public ApiResponse<Vehicle> createVehicle(@RequestBody Vehicle vehicle) {
        return ApiResponse.success("车辆创建成功", vehicleService.createVehicle(vehicle));
    }

    @PutMapping("/{id}")
    public ApiResponse<Vehicle> updateVehicle(@PathVariable Long id, @RequestBody Vehicle vehicle) {
        return ApiResponse.success("车辆更新成功", vehicleService.updateVehicle(id, vehicle));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<Vehicle> updateVehicleStatus(
            @PathVariable Long id,
            @RequestParam String status,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) String operator) {
        Vehicle.VehicleStatus newStatus = Vehicle.VehicleStatus.valueOf(status.toUpperCase());
        return ApiResponse.success("状态更新成功",
                vehicleService.updateVehicleStatus(id, newStatus, reason, operator));
    }

    @PutMapping("/{id}/location")
    public ApiResponse<Vehicle> updateVehicleLocation(
            @PathVariable Long id,
            @RequestParam Double latitude,
            @RequestParam Double longitude,
            @RequestParam(required = false) Integer batteryLevel) {
        return ApiResponse.success("位置更新成功",
                vehicleService.updateVehicleLocation(id, latitude, longitude, batteryLevel));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteVehicle(@PathVariable Long id) {
        vehicleService.deleteVehicle(id);
        return ApiResponse.success("车辆删除成功", null);
    }
}