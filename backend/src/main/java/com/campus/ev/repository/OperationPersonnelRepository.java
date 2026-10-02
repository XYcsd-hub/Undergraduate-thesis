package com.campus.ev.repository;

import com.campus.ev.entity.OperationPersonnel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface OperationPersonnelRepository extends JpaRepository<OperationPersonnel, Long> {
    Optional<OperationPersonnel> findByEmployeeNumber(String employeeNumber);
    List<OperationPersonnel> findByStatus(OperationPersonnel.PersonnelStatus status);
    List<OperationPersonnel> findByOperationArea(String operationArea);

    @Query("SELECT p FROM OperationPersonnel p WHERE p.status = 'AVAILABLE' AND p.operationArea = :area")
    List<OperationPersonnel> findAvailableByArea(String area);

    @Query("SELECT COUNT(p) FROM OperationPersonnel p WHERE p.status = :status")
    Long countByStatus(OperationPersonnel.PersonnelStatus status);
}