package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.BatteryStation;
import com.campus.ev.service.BatteryStationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/stations")
@RequiredArgsConstructor
public class BatteryStationController {
    private final BatteryStationService stationService;

    @GetMapping
    public ApiResponse<List<BatteryStation>> getAllStations() {
        return ApiResponse.success(stationService.getAllStations());
    }

    @GetMapping("/{id}")
    public ApiResponse<BatteryStation> getStationById(@PathVariable Long id) {
        return stationService.getStationById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("换电站不存在"));
    }

    @GetMapping("/code/{stationCode}")
    public ApiResponse<BatteryStation> getStationByCode(@PathVariable String stationCode) {
        return stationService.getStationByCode(stationCode)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("换电站不存在"));
    }

    @GetMapping("/status/{status}")
    public ApiResponse<List<BatteryStation>> getStationsByStatus(@PathVariable String status) {
        BatteryStation.StationStatus stationStatus = BatteryStation.StationStatus.valueOf(status.toUpperCase());
        return ApiResponse.success(stationService.getStationsByStatus(stationStatus));
    }

    @GetMapping("/{id}/statistics")
    public ApiResponse<Map<String, Object>> getStationStatistics(@PathVariable Long id) {
        return ApiResponse.success(stationService.getStationStatistics(id));
    }

    @PostMapping
    public ApiResponse<BatteryStation> createStation(@RequestBody BatteryStation station) {
        return ApiResponse.success("换电站创建成功", stationService.createStation(station));
    }

    @PutMapping("/{id}")
    public ApiResponse<BatteryStation> updateStation(
            @PathVariable Long id,
            @RequestBody BatteryStation station) {
        return ApiResponse.success("换电站更新成功", stationService.updateStation(id, station));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<BatteryStation> updateStationStatus(
            @PathVariable Long id,
            @RequestParam String status) {
        BatteryStation.StationStatus stationStatus = BatteryStation.StationStatus.valueOf(status.toUpperCase());
        return ApiResponse.success("状态更新成功", stationService.updateStationStatus(id, stationStatus));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteStation(@PathVariable Long id) {
        stationService.deleteStation(id);
        return ApiResponse.success("换电站删除成功", null);
    }
}