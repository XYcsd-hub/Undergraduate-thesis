package com.campus.ev.repository;

import com.campus.ev.entity.Battery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface BatteryRepository extends JpaRepository<Battery, Long> {
    Optional<Battery> findByBatteryNumber(String batteryNumber);
    List<Battery> findByHealthStatus(Battery.BatteryHealthStatus healthStatus);
    List<Battery> findByStationId(Long stationId);

    @Query("SELECT b FROM Battery b WHERE b.currentVehicleId IS NOT NULL")
    List<Battery> findInUse();

    @Query("SELECT b FROM Battery b WHERE b.stationId IS NOT NULL")
    List<Battery> findAtStation();

    @Query("SELECT b FROM Battery b WHERE b.healthPercentage < :threshold")
    List<Battery> findLowHealthBatteries(Double threshold);

    @Query("SELECT COUNT(b) FROM Battery b WHERE b.healthStatus = :status")
    Long countByHealthStatus(Battery.BatteryHealthStatus status);
}