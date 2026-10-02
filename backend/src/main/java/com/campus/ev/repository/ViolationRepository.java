package com.campus.ev.repository;

import com.campus.ev.entity.Violation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ViolationRepository extends JpaRepository<Violation, Long> {
    Optional<Violation> findByViolationNumber(String violationNumber);
    List<Violation> findByStatus(Violation.ViolationStatus status);
    List<Violation> findByVehicleId(Long vehicleId);
    List<Violation> findByType(Violation.ViolationType type);

    @Query("SELECT v FROM Violation v WHERE v.createTime BETWEEN :start AND :end")
    List<Violation> findByDateRange(LocalDateTime start, LocalDateTime end);

    @Query("SELECT COUNT(v) FROM Violation v WHERE v.status = :status")
    Long countByStatus(Violation.ViolationStatus status);

    @Query("SELECT v.type, COUNT(v) FROM Violation v GROUP BY v.type")
    List<Object[]> countByType();
}