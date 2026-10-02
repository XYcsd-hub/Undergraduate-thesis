package com.campus.ev.repository;

import com.campus.ev.entity.Vehicle;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    Optional<Vehicle> findByVehicleNumber(String vehicleNumber);
    List<Vehicle> findByStatus(Vehicle.VehicleStatus status);
    List<Vehicle> findByParkingLotId(Long parkingLotId);
    List<Vehicle> findByBatteryLevelLessThan(Integer level);

    @Query("SELECT v FROM Vehicle v WHERE v.batteryLevel < :level AND v.status = 'IN_USE'")
    List<Vehicle> findLowBatteryVehicles(Integer level);

    @Query("SELECT COUNT(v) FROM Vehicle v WHERE v.status = :status")
    Long countByStatus(Vehicle.VehicleStatus status);

    @Query("SELECT v.parkingLotId, COUNT(v) FROM Vehicle v GROUP BY v.parkingLotId")
    List<Object[]> countByParkingLotIdGroup();

    @Query("SELECT COUNT(v) FROM Vehicle v WHERE v.parkingLotId = :parkingLotId")
    Long countByParkingLotId(Long parkingLotId);
}