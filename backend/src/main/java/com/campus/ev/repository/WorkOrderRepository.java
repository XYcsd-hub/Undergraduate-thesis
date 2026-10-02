package com.campus.ev.repository;

import com.campus.ev.entity.WorkOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {
    Optional<WorkOrder> findByOrderNumber(String orderNumber);
    List<WorkOrder> findByStatus(WorkOrder.OrderStatus status);
    List<WorkOrder> findByType(WorkOrder.OrderType type);
    List<WorkOrder> findByPersonnelId(Long personnelId);

    @Query("SELECT w FROM WorkOrder w WHERE w.createTime BETWEEN :start AND :end")
    List<WorkOrder> findByDateRange(LocalDateTime start, LocalDateTime end);

    @Query("SELECT COUNT(w) FROM WorkOrder w WHERE w.status = :status")
    Long countByStatus(WorkOrder.OrderStatus status);

    @Query("SELECT w.type, COUNT(w) FROM WorkOrder w GROUP BY w.type")
    List<Object[]> countByType();

    @Query("SELECT w.sourceArea, COUNT(w) FROM WorkOrder w GROUP BY w.sourceArea")
    List<Object[]> countBySourceArea();
}