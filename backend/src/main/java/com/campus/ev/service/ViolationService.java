package com.campus.ev.service;

import com.campus.ev.entity.*;
import com.campus.ev.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ViolationService {
    private final ViolationRepository violationRepository;
    private final WorkOrderRepository workOrderRepository;

    private String generateViolationNumber() {
        return "VIO" + System.currentTimeMillis();
    }

    public List<Violation> getAllViolations() {
        return violationRepository.findAll();
    }

    public Optional<Violation> getViolationById(Long id) {
        return violationRepository.findById(id);
    }

    public Optional<Violation> getViolationByNumber(String violationNumber) {
        return violationRepository.findByViolationNumber(violationNumber);
    }

    public List<Violation> getViolationsByStatus(Violation.ViolationStatus status) {
        return violationRepository.findByStatus(status);
    }

    public List<Violation> getViolationsByType(Violation.ViolationType type) {
        return violationRepository.findByType(type);
    }

    public List<Violation> getViolationsByVehicle(Long vehicleId) {
        return violationRepository.findByVehicleId(vehicleId);
    }

    public List<Violation> getViolationsByDateRange(LocalDateTime start, LocalDateTime end) {
        return violationRepository.findByDateRange(start, end);
    }

    @Transactional
    public Violation createViolation(Violation violation) {
        if (violation.getViolationNumber() == null) {
            violation.setViolationNumber(generateViolationNumber());
        }
        return violationRepository.save(violation);
    }

    @Transactional
    public Violation updateViolationStatus(Long id, Violation.ViolationStatus status) {
        Violation violation = violationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("违规记录不存在"));
        violation.setStatus(status);
        return violationRepository.save(violation);
    }

    @Transactional
    public Violation handleViolation(Long id, String handlingResult, Long workOrderId) {
        Violation violation = violationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("违规记录不存在"));
        violation.setStatus(Violation.ViolationStatus.RESOLVED);
        violation.setHandlingResult(handlingResult);
        if (workOrderId != null) {
            violation.setWorkOrderId(workOrderId);
            WorkOrder workOrder = workOrderRepository.findById(workOrderId).orElse(null);
            if (workOrder != null) {
                violation.setWorkOrderNumber(workOrder.getOrderNumber());
            }
        }
        return violationRepository.save(violation);
    }

    public Long countByStatus(Violation.ViolationStatus status) {
        return violationRepository.countByStatus(status);
    }

    public Map<String, Long> getViolationStatistics() {
        List<Object[]> results = violationRepository.countByType();
        Map<String, Long> stats = new HashMap<>();
        for (Object[] result : results) {
            stats.put(((Violation.ViolationType) result[0]).name(), (Long) result[1]);
        }
        return stats;
    }

    @Transactional
    public Violation autoDetectParkingViolation(Long vehicleId, String vehicleNumber,
                                                 Double latitude, Double longitude, String location) {
        Violation violation = Violation.builder()
                .violationNumber(generateViolationNumber())
                .vehicleId(vehicleId)
                .vehicleNumber(vehicleNumber)
                .type(Violation.ViolationType.ILLEGAL_PARKING)
                .latitude(latitude)
                .longitude(longitude)
                .location(location)
                .violationTime(LocalDateTime.now())
                .status(Violation.ViolationStatus.DETECTED)
                .description("检测到车辆在禁停区域停车")
                .build();
        return violationRepository.save(violation);
    }

    @Transactional
    public void deleteViolation(Long id) {
        violationRepository.deleteById(id);
    }
}