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
public class BatteryStationService {
    private final BatteryStationRepository stationRepository;
    private final BatteryRepository batteryRepository;

    public List<BatteryStation> getAllStations() {
        return stationRepository.findAll();
    }

    public Optional<BatteryStation> getStationById(Long id) {
        return stationRepository.findById(id);
    }

    public Optional<BatteryStation> getStationByCode(String stationCode) {
        return stationRepository.findByStationCode(stationCode);
    }

    public List<BatteryStation> getStationsByStatus(BatteryStation.StationStatus status) {
        return stationRepository.findByStatus(status);
    }

    @Transactional
    public BatteryStation createStation(BatteryStation station) {
        if (station.getStationCode() == null) {
            station.setStationCode("ST" + System.currentTimeMillis());
        }
        return stationRepository.save(station);
    }

    @Transactional
    public BatteryStation updateStation(Long id, BatteryStation stationDetails) {
        BatteryStation station = stationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("换电站不存在"));
        station.setStationName(stationDetails.getStationName());
        station.setAddress(stationDetails.getAddress());
        station.setLatitude(stationDetails.getLatitude());
        station.setLongitude(stationDetails.getLongitude());
        station.setTotalSlots(stationDetails.getTotalSlots());
        station.setTotalBatteries(stationDetails.getTotalBatteries());
        return stationRepository.save(station);
    }

    @Transactional
    public BatteryStation updateStationStatus(Long id, BatteryStation.StationStatus status) {
        BatteryStation station = stationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("换电站不存在"));
        station.setStatus(status);
        return stationRepository.save(station);
    }

    @Transactional
    public void deleteStation(Long id) {
        stationRepository.deleteById(id);
    }

    public Map<String, Object> getStationStatistics(Long stationId) {
        BatteryStation station = stationRepository.findById(stationId)
                .orElseThrow(() -> new RuntimeException("换电站不存在"));
        List<Battery> stationBatteries = batteryRepository.findByStationId(stationId);

        Map<String, Object> stats = new HashMap<>();
        stats.put("stationName", station.getStationName());
        stats.put("totalBatteries", station.getTotalBatteries());
        stats.put("availableBatteries", station.getAvailableBatteries());
        stats.put("chargingSlots", station.getChargingSlots());
        stats.put("batteryList", stationBatteries);

        long goodCount = stationBatteries.stream()
                .filter(b -> b.getHealthStatus() == Battery.BatteryHealthStatus.GOOD)
                .count();
        long poorCount = stationBatteries.stream()
                .filter(b -> b.getHealthStatus() == Battery.BatteryHealthStatus.POOR ||
                             b.getHealthStatus() == Battery.BatteryHealthStatus.CRITICAL)
                .count();

        stats.put("goodBatteries", goodCount);
        stats.put("poorBatteries", poorCount);

        return stats;
    }

    public Long countByStatus(BatteryStation.StationStatus status) {
        return stationRepository.countByStatus(status);
    }
}