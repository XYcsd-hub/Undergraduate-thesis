package com.campus.ev.service;

import com.campus.ev.entity.MaintenanceRecord;
import com.campus.ev.entity.Vehicle;
import com.campus.ev.repository.MaintenanceRecordRepository;
import com.campus.ev.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MaintenanceService {
    private final MaintenanceRecordRepository maintenanceRecordRepository;
    private final VehicleRepository vehicleRepository;

    public List<MaintenanceRecord> getAllMaintenanceRecords() {
        return maintenanceRecordRepository.findAll();
    }

    public Optional<MaintenanceRecord> getMaintenanceRecordById(Long id) {
        return maintenanceRecordRepository.findById(id);
    }

    public List<MaintenanceRecord> getMaintenanceRecordsByVehicle(Long vehicleId) {
        return maintenanceRecordRepository.findByVehicleIdOrderByDateDesc(vehicleId);
    }

    public List<MaintenanceRecord> getMaintenanceRecordsByType(MaintenanceRecord.MaintenanceType type) {
        return maintenanceRecordRepository.findByType(type);
    }

    public List<MaintenanceRecord> getMaintenanceRecordsByDateRange(LocalDateTime start, LocalDateTime end) {
        return maintenanceRecordRepository.findByDateRange(start, end);
    }

    public List<MaintenanceRecord> getUpcomingMaintenance() {
        LocalDateTime futureDate = LocalDateTime.now().plusDays(7);
        return maintenanceRecordRepository.findUpcomingMaintenance(futureDate);
    }

    @Transactional
    public MaintenanceRecord createMaintenanceRecord(MaintenanceRecord record) {
        return maintenanceRecordRepository.save(record);
    }

    @Transactional
    public MaintenanceRecord updateMaintenanceRecord(Long id, MaintenanceRecord recordDetails) {
        MaintenanceRecord record = maintenanceRecordRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("维保记录不存在"));
        record.setType(recordDetails.getType());
        record.setDescription(recordDetails.getDescription());
        record.setCost(recordDetails.getCost());
        record.setOperator(recordDetails.getOperator());
        record.setWorkshop(recordDetails.getWorkshop());
        record.setMaintenanceDate(recordDetails.getMaintenanceDate());
        record.setNextMaintenanceDate(recordDetails.getNextMaintenanceDate());
        return maintenanceRecordRepository.save(record);
    }

    @Transactional
    public void deleteMaintenanceRecord(Long id) {
        maintenanceRecordRepository.deleteById(id);
    }

    @Transactional
    public MaintenanceRecord scheduleMaintenance(Long vehicleId, MaintenanceRecord.MaintenanceType type,
                                                  LocalDateTime scheduledDate, String description) {
        Vehicle vehicle = vehicleRepository.findById(vehicleId)
                .orElseThrow(() -> new RuntimeException("车辆不存在"));

        MaintenanceRecord record = MaintenanceRecord.builder()
                .vehicleId(vehicleId)
                .vehicleNumber(vehicle.getVehicleNumber())
                .type(type)
                .description(description)
                .maintenanceDate(scheduledDate)
                .build();

        return maintenanceRecordRepository.save(record);
    }
}