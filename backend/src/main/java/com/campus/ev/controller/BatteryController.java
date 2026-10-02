package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.Battery;
import com.campus.ev.service.BatteryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/batteries")
@RequiredArgsConstructor
public class BatteryController {
    private final BatteryService batteryService;

    @GetMapping
    public ApiResponse<List<Battery>> getAllBatteries() {
        return ApiResponse.success(batteryService.getAllBatteries());
    }

    @GetMapping("/{id}")
    public ApiResponse<Battery> getBatteryById(@PathVariable Long id) {
        return batteryService.getBatteryById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("电池不存在"));
    }

    @GetMapping("/number/{batteryNumber}")
    public ApiResponse<Battery> getBatteryByNumber(@PathVariable String batteryNumber) {
        return batteryService.getBatteryByNumber(batteryNumber)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("电池不存在"));
    }

    @GetMapping("/health/{healthStatus}")
    public ApiResponse<List<Battery>> getBatteriesByHealthStatus(@PathVariable String healthStatus) {
        Battery.BatteryHealthStatus status = Battery.BatteryHealthStatus.valueOf(healthStatus.toUpperCase());
        return ApiResponse.success(batteryService.getBatteriesByHealthStatus(status));
    }

    @GetMapping("/low-health")
    public ApiResponse<List<Battery>> getLowHealthBatteries(
            @RequestParam(defaultValue = "50.0") Double threshold) {
        return ApiResponse.success(batteryService.getLowHealthBatteries(threshold));
    }

    @GetMapping("/station/{stationId}")
    public ApiResponse<List<Battery>> getBatteriesAtStation(@PathVariable Long stationId) {
        return ApiResponse.success(batteryService.getBatteriesAtStation(stationId));
    }

    @GetMapping("/statistics")
    public ApiResponse<Map<String, Long>> getBatteryStatistics() {
        return ApiResponse.success(batteryService.getBatteryStatistics());
    }

    @PostMapping
    public ApiResponse<Battery> createBattery(@RequestBody Battery battery) {
        return ApiResponse.success("电池创建成功", batteryService.createBattery(battery));
    }

    @PutMapping("/{id}")
    public ApiResponse<Battery> updateBattery(@PathVariable Long id, @RequestBody Battery battery) {
        return ApiResponse.success("电池更新成功", batteryService.updateBattery(id, battery));
    }

    @PostMapping("/{id}/charge-cycle")
    public ApiResponse<Battery> recordChargeCycle(@PathVariable Long id) {
        return ApiResponse.success("充电周期已记录", batteryService.recordChargeCycle(id));
    }

    @PostMapping("/{id}/swap-to-vehicle")
    public ApiResponse<Battery> swapBatteryToVehicle(
            @PathVariable Long id,
            @RequestParam Long vehicleId) {
        return ApiResponse.success("电池已换至车辆", batteryService.swapBatteryToVehicle(id, vehicleId));
    }

    @PostMapping("/{id}/swap-to-station")
    public ApiResponse<Battery> swapBatteryToStation(
            @PathVariable Long id,
            @RequestParam Long stationId) {
        return ApiResponse.success("电池已换至电站", batteryService.swapBatteryToStation(id, stationId));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteBattery(@PathVariable Long id) {
        batteryService.deleteBattery(id);
        return ApiResponse.success("电池删除成功", null);
    }
}