package com.campus.ev.service;

import com.campus.ev.entity.*;
import com.campus.ev.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class BatteryService {
    private final BatteryRepository batteryRepository;
    private final BatteryStationRepository stationRepository;
    private final VehicleRepository vehicleRepository;

    public List<Battery> getAllBatteries() {
        return batteryRepository.findAll();
    }

    public Optional<Battery> getBatteryById(Long id) {
        return batteryRepository.findById(id);
    }

    public Optional<Battery> getBatteryByNumber(String batteryNumber) {
        return batteryRepository.findByBatteryNumber(batteryNumber);
    }

    public List<Battery> getBatteriesByHealthStatus(Battery.BatteryHealthStatus healthStatus) {
        return batteryRepository.findByHealthStatus(healthStatus);
    }

    public List<Battery> getLowHealthBatteries(Double threshold) {
        return batteryRepository.findLowHealthBatteries(threshold);
    }

    public List<Battery> getBatteriesAtStation(Long stationId) {
        return batteryRepository.findByStationId(stationId);
    }

    @Transactional
    public Battery createBattery(Battery battery) {
        return batteryRepository.save(battery);
    }

    @Transactional
    public Battery updateBattery(Long id, Battery batteryDetails) {
        Battery battery = batteryRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("电池不存在"));
        battery.setBatteryModel(batteryDetails.getBatteryModel());
        return batteryRepository.save(battery);
    }

    @Transactional
    public Battery recordChargeCycle(Long batteryId) {
        Battery battery = batteryRepository.findById(batteryId)
                .orElseThrow(() -> new RuntimeException("电池不存在"));
        battery.setUsedChargeCycles(battery.getUsedChargeCycles() + 1);

        double healthPercentage = Math.max(0, 100 - (battery.getUsedChargeCycles() * 0.5));
        battery.setHealthPercentage(healthPercentage);

        if (healthPercentage < 30) {
            battery.setHealthStatus(Battery.BatteryHealthStatus.CRITICAL);
        } else if (healthPercentage < 50) {
            battery.setHealthStatus(Battery.BatteryHealthStatus.POOR);
        } else if (healthPercentage < 80) {
            battery.setHealthStatus(Battery.BatteryHealthStatus.FAIR);
        } else {
            battery.setHealthStatus(Battery.BatteryHealthStatus.GOOD);
        }

        return batteryRepository.save(battery);
    }

    @Transactional
    public Battery swapBatteryToVehicle(Long batteryId, Long vehicleId) {
        Battery battery = batteryRepository.findById(batteryId)
                .orElseThrow(() -> new RuntimeException("电池不存在"));
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new RuntimeException("车辆不存在"));

        if (battery.getCurrentVehicleId() != null) {
            Vehicle oldVehicle = vehicleRepository.findById(battery.getCurrentVehicleId()).orElse(null);
            if (oldVehicle != null) {
                oldVehicle.setBatteryLevel(0);
                vehicleRepository.save(oldVehicle);
            }
        }

        battery.setCurrentVehicleId(vehicleId);
        battery.setCurrentVehicleNumber(vehicle.getVehicleNumber());
        battery.setStationId(null);
        battery.setStationName(null);
        battery.setLastSwapTime(LocalDateTime.now());

        vehicle.setBatteryLevel(100);
        vehicleRepository.save(vehicle);

        return batteryRepository.save(battery);
    }

    @Transactional
    public Battery swapBatteryToStation(Long batteryId, Long stationId) {
        Battery battery = batteryRepository.findById(batteryId)
                .orElseThrow(() -> new RuntimeException("电池不存在"));
        BatteryStation station = stationRepository.findById(stationId)
                .orElseThrow(() -> new RuntimeException("换电站不存在"));

        if (battery.getCurrentVehicleId() != null) {
            Vehicle vehicle = vehicleRepository.findById(battery.getCurrentVehicleId()).orElse(null);
            if (vehicle != null) {
                vehicle.setBatteryLevel(0);
                vehicleRepository.save(vehicle);
            }
        }

        battery.setCurrentVehicleId(null);
        battery.setCurrentVehicleNumber(null);
        battery.setStationId(stationId);
        battery.setStationName(station.getStationName());
        battery.setLastSwapTime(LocalDateTime.now());

        recordChargeCycle(batteryId);

        station.setAvailableBatteries(station.getAvailableBatteries() + 1);
        stationRepository.save(station);

        return batteryRepository.save(battery);
    }

    @Transactional
    public void deleteBattery(Long id) {
        batteryRepository.deleteById(id);
    }

    public Map<String, Long> getBatteryStatistics() {
        Map<String, Long> stats = new HashMap<>();
        for (Battery.BatteryHealthStatus status : Battery.BatteryHealthStatus.values()) {
            stats.put(status.name(), batteryRepository.countByHealthStatus(status));
        }
        return stats;
    }
}