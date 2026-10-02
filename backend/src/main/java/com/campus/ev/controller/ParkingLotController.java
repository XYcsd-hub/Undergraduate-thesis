package com.campus.ev.controller;

import com.campus.ev.dto.ApiResponse;
import com.campus.ev.entity.ParkingLot;
import com.campus.ev.service.ParkingLotService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/parking-lots")
@RequiredArgsConstructor
public class ParkingLotController {
    private final ParkingLotService parkingLotService;

    @GetMapping
    public ApiResponse<List<ParkingLot>> getAllParkingLots() {
        return ApiResponse.success(parkingLotService.getAllParkingLots());
    }

    @GetMapping("/{id}")
    public ApiResponse<ParkingLot> getParkingLotById(@PathVariable Long id) {
        return parkingLotService.getParkingLotById(id)
                .map(ApiResponse::success)
                .orElse(ApiResponse.error("停车点不存在"));
    }

    @PostMapping
    public ApiResponse<ParkingLot> createParkingLot(@RequestBody ParkingLot parkingLot) {
        return ApiResponse.success("停车点创建成功", parkingLotService.createParkingLot(parkingLot));
    }

    @PutMapping("/{id}")
    public ApiResponse<ParkingLot> updateParkingLot(@PathVariable Long id, @RequestBody ParkingLot parkingLot) {
        return ApiResponse.success("停车点更新成功", parkingLotService.updateParkingLot(id, parkingLot));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteParkingLot(@PathVariable Long id) {
        parkingLotService.deleteParkingLot(id);
        return ApiResponse.success("停车点删除成功", null);
    }
}
