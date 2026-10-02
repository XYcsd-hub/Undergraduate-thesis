package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.Accident;
import com.campus.ev.service.AccidentService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/accidents")
@RequiredArgsConstructor
public class AccidentController {
    private final AccidentService accidentService;

    @GetMapping
    public ApiResponse<List<Accident>> getAllAccidents() {
        return ApiResponse.success(accidentService.getAllAccidents());
    }

    @GetMapping("/{id}")
    public ApiResponse<Accident> getAccidentById(@PathVariable Long id) {
        return accidentService.getAccidentById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("事故记录不存在"));
    }

    @GetMapping("/number/{accidentNumber}")
    public ApiResponse<Accident> getAccidentByNumber(@PathVariable String accidentNumber) {
        return accidentService.getAccidentByNumber(accidentNumber)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("事故记录不存在"));
    }

    @GetMapping("/status/{status}")
    public ApiResponse<List<Accident>> getAccidentsByStatus(@PathVariable String status) {
        Accident.AccidentStatus accidentStatus = Accident.AccidentStatus.valueOf(status.toUpperCase());
        return ApiResponse.success(accidentService.getAccidentsByStatus(accidentStatus));
    }

    @GetMapping("/vehicle/{vehicleId}")
    public ApiResponse<List<Accident>> getAccidentsByVehicle(@PathVariable Long vehicleId) {
        return ApiResponse.success(accidentService.getAccidentsByVehicle(vehicleId));
    }

    @GetMapping("/date-range")
    public ApiResponse<List<Accident>> getAccidentsByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ApiResponse.success(accidentService.getAccidentsByDateRange(start, end));
    }

    @GetMapping("/statistics")
    public ApiResponse<Map<String, Long>> getAccidentStatistics() {
        return ApiResponse.success(accidentService.getAccidentStatistics());
    }

    @PostMapping
    public ApiResponse<Accident> createAccident(@RequestBody Accident accident) {
        return ApiResponse.success("事故记录创建成功", accidentService.createAccident(accident));
    }

    @PutMapping("/{id}")
    public ApiResponse<Accident> updateAccident(@PathVariable Long id, @RequestBody Accident accident) {
        return ApiResponse.success("事故记录更新成功", accidentService.updateAccident(id, accident));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<Accident> updateAccidentStatus(
            @PathVariable Long id,
            @RequestParam String status) {
        Accident.AccidentStatus accidentStatus = Accident.AccidentStatus.valueOf(status.toUpperCase());
        return ApiResponse.success("状态更新成功", accidentService.updateAccidentStatus(id, accidentStatus));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteAccident(@PathVariable Long id) {
        accidentService.deleteAccident(id);
        return ApiResponse.success("事故记录删除成功", null);
    }
}