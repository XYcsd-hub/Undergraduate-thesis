package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.dto.DashboardStats;
import com.campus.ev.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final DashboardService dashboardService;

    @GetMapping("/stats")
    public ApiResponse<DashboardStats> getDashboardStats() {
        return ApiResponse.success(dashboardService.getDashboardStats());
    }

    @GetMapping("/area/{area}")
    public ApiResponse<Map<String, Object>> getAreaAnalysis(@PathVariable String area) {
        return ApiResponse.success(dashboardService.getAreaAnalysis(area));
    }

    @GetMapping("/time-analysis")
    public ApiResponse<Map<String, Object>> getTimeAnalysis(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ApiResponse.success(dashboardService.getTimeAnalysis(start, end));
    }

    @GetMapping("/predict")
    public ApiResponse<Map<String, Object>> predictDemand(
            @RequestParam String area,
            @RequestParam(defaultValue = "2") int hoursAhead) {
        return ApiResponse.success(dashboardService.predictDemand(area, hoursAhead));
    }
}