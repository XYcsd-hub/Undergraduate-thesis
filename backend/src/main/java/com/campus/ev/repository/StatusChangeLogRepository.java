package com.campus.ev.repository;

import com.campus.ev.entity.StatusChangeLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface StatusChangeLogRepository extends JpaRepository<StatusChangeLog, Long> {
    List<StatusChangeLog> findByEntityTypeAndEntityId(String entityType, Long entityId);
    List<StatusChangeLog> findByVehicleNumberOrderByChangeTimeDesc(String vehicleNumber);
}