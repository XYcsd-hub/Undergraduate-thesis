package com.campus.ev.repository;

import com.campus.ev.entity.Accident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface AccidentRepository extends JpaRepository<Accident, Long> {
    Optional<Accident> findByAccidentNumber(String accidentNumber);
    List<Accident> findByStatus(Accident.AccidentStatus status);
    List<Accident> findByVehicleId(Long vehicleId);

    @Query("SELECT a FROM Accident a WHERE a.accidentTime BETWEEN :start AND :end")
    List<Accident> findByDateRange(LocalDateTime start, LocalDateTime end);

    @Query("SELECT COUNT(a) FROM Accident a WHERE a.status = :status")
    Long countByStatus(Accident.AccidentStatus status);

    @Query("SELECT a.type, COUNT(a) FROM Accident a GROUP BY a.type")
    List<Object[]> countByType();
}