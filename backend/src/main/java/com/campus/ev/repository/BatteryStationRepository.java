package com.campus.ev.repository;

import com.campus.ev.entity.BatteryStation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface BatteryStationRepository extends JpaRepository<BatteryStation, Long> {
    Optional<BatteryStation> findByStationCode(String stationCode);
    List<BatteryStation> findByStatus(BatteryStation.StationStatus status);

    @Query("SELECT COUNT(s) FROM BatteryStation s WHERE s.status = :status")
    Long countByStatus(BatteryStation.StationStatus status);
}