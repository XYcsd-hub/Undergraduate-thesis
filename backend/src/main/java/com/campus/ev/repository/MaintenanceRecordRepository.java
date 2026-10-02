package com.campus.ev.repository;

import com.campus.ev.entity.MaintenanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, Long> {
    List<MaintenanceRecord> findByVehicleId(Long vehicleId);
    List<MaintenanceRecord> findByType(MaintenanceRecord.MaintenanceType type);

    @Query("SELECT m FROM MaintenanceRecord m WHERE m.maintenanceDate BETWEEN :start AND :end")
    List<MaintenanceRecord> findByDateRange(LocalDateTime start, LocalDateTime end);

    @Query("SELECT m FROM MaintenanceRecord m WHERE m.vehicleId = :vehicleId ORDER BY m.maintenanceDate DESC")
    List<MaintenanceRecord> findByVehicleIdOrderByDateDesc(Long vehicleId);

    @Query("SELECT m FROM MaintenanceRecord m WHERE m.nextMaintenanceDate <= :date")
    List<MaintenanceRecord> findUpcomingMaintenance(LocalDateTime date);
}