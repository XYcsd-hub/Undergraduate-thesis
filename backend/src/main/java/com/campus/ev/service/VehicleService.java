package com.campus.ev.service;

import com.campus.ev.entity.*;
import com.campus.ev.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class VehicleService {
    private final VehicleRepository vehicleRepository;
    private final StatusChangeLogRepository statusChangeLogRepository;

    public List<Vehicle> getAllVehicles() {
        List<Vehicle> vehicles = vehicleRepository.findAll();
        System.out.println("所有车辆:");
        vehicles.forEach(v -> {
            System.out.println("  车辆: " + v.getVehicleNumber() + " - parkingLotId: " + v.getParkingLotId());
        });
        return vehicles;
    }

    public Optional<Vehicle> getVehicleById(Long id) {
        return vehicleRepository.findById(id);
    }

    public Optional<Vehicle> getVehicleByNumber(String vehicleNumber) {
        return vehicleRepository.findByVehicleNumber(vehicleNumber);
    }

    public List<Vehicle> getVehiclesByStatus(Vehicle.VehicleStatus status) {
        return vehicleRepository.findByStatus(status);
    }

    public List<Vehicle> getVehiclesByArea(String area) {
        return vehicleRepository.findByParkingLotId(Long.parseLong(area));
    }

    public List<Vehicle> getLowBatteryVehicles(Integer level) {
        return vehicleRepository.findLowBatteryVehicles(level);
    }

    @Transactional
    public Vehicle createVehicle(Vehicle vehicle) {
        return vehicleRepository.save(vehicle);
    }

    @Transactional
    public Vehicle updateVehicle(Long id, Vehicle vehicleDetails) {
        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("车辆不存在"));
        vehicle.setVehicleNumber(vehicleDetails.getVehicleNumber());
        vehicle.setParkingLotId(vehicleDetails.getParkingLotId());
        vehicle.setDeploymentTime(vehicleDetails.getDeploymentTime());
        return vehicleRepository.save(vehicle);
    }

    @Transactional
    public Vehicle updateVehicleStatus(Long id, Vehicle.VehicleStatus newStatus, String reason, String operator) {
        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("车辆不存在"));

        StatusChangeLog log = StatusChangeLog.builder()
                .entityType("VEHICLE")
                .entityId(id)
                .vehicleNumber(vehicle.getVehicleNumber())
                .oldStatus(vehicle.getStatus().name())
                .newStatus(newStatus.name())
                .changeReason(reason)
                .operator(operator)
                .changeTime(LocalDateTime.now())
                .build();
        statusChangeLogRepository.save(log);

        vehicle.setStatus(newStatus);
        return vehicleRepository.save(vehicle);
    }

    @Transactional
    public Vehicle updateVehicleLocation(Long id, Double latitude, Double longitude, Integer batteryLevel) {
        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("车辆不存在"));
        vehicle.setLatitude(latitude);
        vehicle.setLongitude(longitude);
        if (batteryLevel != null) {
            vehicle.setBatteryLevel(batteryLevel);
        }
        return vehicleRepository.save(vehicle);
    }

    @Transactional
    public void deleteVehicle(Long id) {
        vehicleRepository.deleteById(id);
    }


    public Map<String, Long> getVehicleStatistics() {
        List<Object[]> results = vehicleRepository.countByParkingLotIdGroup();
        Map<String, Long> stats = new HashMap<>();
        for (Object[] result : results) {
            stats.put(String.valueOf(result[0]), (Long) result[1]);
        }
        return stats;
    }

    public Long countByStatus(Vehicle.VehicleStatus status) {
        return vehicleRepository.countByStatus(status);
    }

    public List<StatusChangeLog> getStatusChangeHistory(Long vehicleId) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new RuntimeException("车辆不存在"));
        return statusChangeLogRepository.findByVehicleNumberOrderByChangeTimeDesc(vehicle.getVehicleNumber());
    }

    public List<StatusChangeLog> getStatusChangeHistoryByVehicleNumber(String vehicleNumber) {
        return statusChangeLogRepository.findByVehicleNumberOrderByChangeTimeDesc(vehicleNumber);
    }
}