package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.OperationPersonnel;
import com.campus.ev.service.OperationPersonnelService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/personnel")
@RequiredArgsConstructor
public class OperationPersonnelController {
    private final OperationPersonnelService personnelService;

    @GetMapping
    public ApiResponse<List<OperationPersonnel>> getAllPersonnel() {
        return ApiResponse.success(personnelService.getAllPersonnel());
    }

    @GetMapping("/{id}")
    public ApiResponse<OperationPersonnel> getPersonnelById(@PathVariable Long id) {
        return personnelService.getPersonnelById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("运维人员不存在"));
    }

    @GetMapping("/employee/{employeeNumber}")
    public ApiResponse<OperationPersonnel> getPersonnelByEmployeeNumber(@PathVariable String employeeNumber) {
        return personnelService.getPersonnelByEmployeeNumber(employeeNumber)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("运维人员不存在"));
    }

    @GetMapping("/status/{status}")
    public ApiResponse<List<OperationPersonnel>> getPersonnelByStatus(@PathVariable String status) {
        OperationPersonnel.PersonnelStatus personnelStatus =
                OperationPersonnel.PersonnelStatus.valueOf(status.toUpperCase());
        return ApiResponse.success(personnelService.getPersonnelByStatus(personnelStatus));
    }

    @GetMapping("/area/{area}")
    public ApiResponse<List<OperationPersonnel>> getPersonnelByArea(@PathVariable String area) {
        return ApiResponse.success(personnelService.getPersonnelByArea(area));
    }

    @GetMapping("/available/{area}")
    public ApiResponse<List<OperationPersonnel>> getAvailablePersonnelByArea(@PathVariable String area) {
        return ApiResponse.success(personnelService.getAvailablePersonnelByArea(area));
    }

    @GetMapping("/statistics")
    public ApiResponse<Map<String, Long>> getPersonnelStatistics() {
        return ApiResponse.success(personnelService.getPersonnelStatistics());
    }

    @PostMapping
    public ApiResponse<OperationPersonnel> createPersonnel(@RequestBody OperationPersonnel personnel) {
        return ApiResponse.success("运维人员创建成功", personnelService.createPersonnel(personnel));
    }

    @PutMapping("/{id}")
    public ApiResponse<OperationPersonnel> updatePersonnel(
            @PathVariable Long id,
            @RequestBody OperationPersonnel personnel) {
        return ApiResponse.success("运维人员更新成功", personnelService.updatePersonnel(id, personnel));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<OperationPersonnel> updatePersonnelStatus(
            @PathVariable Long id,
            @RequestParam String status) {
        OperationPersonnel.PersonnelStatus personnelStatus =
                OperationPersonnel.PersonnelStatus.valueOf(status.toUpperCase());
        return ApiResponse.success("状态更新成功", personnelService.updatePersonnelStatus(id, personnelStatus));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deletePersonnel(@PathVariable Long id) {
        personnelService.deletePersonnel(id);
        return ApiResponse.success("运维人员删除成功", null);
    }
}