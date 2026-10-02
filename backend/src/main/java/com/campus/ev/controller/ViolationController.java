package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.Violation;
import com.campus.ev.service.ViolationService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/violations")
@RequiredArgsConstructor
public class ViolationController {
    private final ViolationService violationService;

    @GetMapping
    public ApiResponse<List<Violation>> getAllViolations() {
        return ApiResponse.success(violationService.getAllViolations());
    }

    @GetMapping("/{id}")
    public ApiResponse<Violation> getViolationById(@PathVariable Long id) {
        return violationService.getViolationById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("违规记录不存在"));
    }

    @GetMapping("/number/{violationNumber}")
    public ApiResponse<Violation> getViolationByNumber(@PathVariable String violationNumber) {
        return violationService.getViolationByNumber(violationNumber)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("违规记录不存在"));
    }

    @GetMapping("/status/{status}")
    public ApiResponse<List<Violation>> getViolationsByStatus(@PathVariable String status) {
        Violation.ViolationStatus violationStatus = Violation.ViolationStatus.valueOf(status.toUpperCase());
        return ApiResponse.success(violationService.getViolationsByStatus(violationStatus));
    }

    @GetMapping("/type/{type}")
    public ApiResponse<List<Violation>> getViolationsByType(@PathVariable String type) {
        Violation.ViolationType violationType = Violation.ViolationType.valueOf(type.toUpperCase());
        return ApiResponse.success(violationService.getViolationsByType(violationType));
    }

    @GetMapping("/vehicle/{vehicleId}")
    public ApiResponse<List<Violation>> getViolationsByVehicle(@PathVariable Long vehicleId) {
        return ApiResponse.success(violationService.getViolationsByVehicle(vehicleId));
    }

    @GetMapping("/date-range")
    public ApiResponse<List<Violation>> getViolationsByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ApiResponse.success(violationService.getViolationsByDateRange(start, end));
    }

    @GetMapping("/statistics")
    public ApiResponse<Map<String, Long>> getViolationStatistics() {
        return ApiResponse.success(violationService.getViolationStatistics());
    }

    @PostMapping
    public ApiResponse<Violation> createViolation(@RequestBody Violation violation) {
        return ApiResponse.success("违规记录创建成功", violationService.createViolation(violation));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<Violation> updateViolationStatus(
            @PathVariable Long id,
            @RequestParam String status) {
        Violation.ViolationStatus violationStatus = Violation.ViolationStatus.valueOf(status.toUpperCase());
        return ApiResponse.success("状态更新成功", violationService.updateViolationStatus(id, violationStatus));
    }

    @PostMapping("/{id}/handle")
    public ApiResponse<Violation> handleViolation(
            @PathVariable Long id,
            @RequestParam String handlingResult,
            @RequestParam(required = false) Long workOrderId) {
        return ApiResponse.success("处理结果已记录", violationService.handleViolation(id, handlingResult, workOrderId));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteViolation(@PathVariable Long id) {
        violationService.deleteViolation(id);
        return ApiResponse.success("违规记录删除成功", null);
    }
}