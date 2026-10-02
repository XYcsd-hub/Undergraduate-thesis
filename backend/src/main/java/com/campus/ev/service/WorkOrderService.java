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
public class WorkOrderService {
    private final WorkOrderRepository workOrderRepository;
    private final VehicleRepository vehicleRepository;
    private final OperationPersonnelRepository personnelRepository;
    private final StatusChangeLogRepository statusChangeLogRepository;
    private final ParkingLotRepository parkingLotRepository;

    private String generateOrderNumber() {
        return "WO" + System.currentTimeMillis();
    }

    public List<WorkOrder> getAllWorkOrders() {
        return workOrderRepository.findAll();
    }

    public Optional<WorkOrder> getWorkOrderById(Long id) {
        return workOrderRepository.findById(id);
    }

    public Optional<WorkOrder> getWorkOrderByNumber(String orderNumber) {
        return workOrderRepository.findByOrderNumber(orderNumber);
    }

    public List<WorkOrder> getWorkOrdersByStatus(WorkOrder.OrderStatus status) {
        return workOrderRepository.findByStatus(status);
    }

    public List<WorkOrder> getWorkOrdersByType(WorkOrder.OrderType type) {
        return workOrderRepository.findByType(type);
    }

    public List<WorkOrder> getWorkOrdersByPersonnel(Long personnelId) {
        return workOrderRepository.findByPersonnelId(personnelId);
    }

    public List<WorkOrder> getWorkOrdersByDateRange(LocalDateTime start, LocalDateTime end) {
        return workOrderRepository.findByDateRange(start, end);
    }

    @Transactional
    public WorkOrder createWorkOrder(WorkOrder workOrder) {
        if (workOrder.getOrderNumber() == null) {
            workOrder.setOrderNumber(generateOrderNumber());
        }
        if (workOrder.getStatus() == null) {
            workOrder.setStatus(WorkOrder.OrderStatus.PENDING);
        }
        return workOrderRepository.save(workOrder);
    }

    @Transactional
    public WorkOrder assignWorkOrder(Long workOrderId, Long personnelId) {
        WorkOrder workOrder = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new RuntimeException("工单不存在"));
        OperationPersonnel personnel = personnelRepository.findById(personnelId)
                .orElseThrow(() -> new RuntimeException("运维人员不存在"));

        workOrder.setPersonnelId(personnelId);
        workOrder.setPersonnelName(personnel.getName());
        workOrder.setStatus(WorkOrder.OrderStatus.ASSIGNED);
        workOrder.setAssignedTime(LocalDateTime.now());

        personnel.setStatus(OperationPersonnel.PersonnelStatus.BUSY);
        personnelRepository.save(personnel);

        return workOrderRepository.save(workOrder);
    }

    @Transactional
    public WorkOrder acceptWorkOrder(Long workOrderId) {
        WorkOrder workOrder = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new RuntimeException("工单不存在"));
        workOrder.setStatus(WorkOrder.OrderStatus.ACCEPTED);
        workOrder.setAcceptedTime(LocalDateTime.now());
        return workOrderRepository.save(workOrder);
    }

    @Transactional
    public WorkOrder startExecution(Long workOrderId) {
        WorkOrder workOrder = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new RuntimeException("工单不存在"));
        workOrder.setStatus(WorkOrder.OrderStatus.EXECUTING);
        workOrder.setExecutionStartTime(LocalDateTime.now());
        return workOrderRepository.save(workOrder);
    }

    @Transactional
    public WorkOrder completeWorkOrder(Long workOrderId, String evaluation, Integer rating) {
        WorkOrder workOrder = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new RuntimeException("工单不存在"));
        workOrder.setStatus(WorkOrder.OrderStatus.COMPLETED);
        workOrder.setCompletedTime(LocalDateTime.now());
        workOrder.setExecutionEndTime(LocalDateTime.now());
        workOrder.setEvaluation(evaluation);
        workOrder.setRating(rating);

        if (workOrder.getPersonnelId() != null) {
            OperationPersonnel personnel = personnelRepository.findById(workOrder.getPersonnelId())
                    .orElse(null);
            if (personnel != null) {
                personnel.setStatus(OperationPersonnel.PersonnelStatus.AVAILABLE);
                personnelRepository.save(personnel);
            }
        }

        if (workOrder.getVehicleId() != null && workOrder.getType() == WorkOrder.OrderType.BATTERY_SWAP) {
            Vehicle vehicle = vehicleRepository.findById(workOrder.getVehicleId()).orElse(null);
            if (vehicle != null) {
                vehicle.setBatteryLevel(100);
                vehicleRepository.save(vehicle);
            }
        }

        return workOrderRepository.save(workOrder);
    }

    @Transactional
    public WorkOrder handleException(Long workOrderId, String reason) {
        WorkOrder workOrder = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new RuntimeException("工单不存在"));
        workOrder.setStatus(WorkOrder.OrderStatus.EXCEPTION);
        workOrder.setExceptionReason(reason);

        if (workOrder.getPersonnelId() != null) {
            OperationPersonnel personnel = personnelRepository.findById(workOrder.getPersonnelId())
                    .orElse(null);
            if (personnel != null) {
                personnel.setStatus(OperationPersonnel.PersonnelStatus.AVAILABLE);
                personnelRepository.save(personnel);
            }
        }

        return workOrderRepository.save(workOrder);
    }

    @Transactional
    public WorkOrder cancelWorkOrder(Long workOrderId) {
        WorkOrder workOrder = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new RuntimeException("工单不存在"));
        workOrder.setStatus(WorkOrder.OrderStatus.CANCELLED);
        return workOrderRepository.save(workOrder);
    }

    @Transactional
    public void deleteWorkOrder(Long workOrderId) {
        System.out.println("正在删除工单，ID: " + workOrderId);
        workOrderRepository.deleteById(workOrderId);
        System.out.println("工单删除成功");
    }

    public Long countByStatus(WorkOrder.OrderStatus status) {
        return workOrderRepository.countByStatus(status);
    }

    public Map<String, Long> getWorkOrderStatistics() {
        List<Object[]> typeResults = workOrderRepository.countByType();
        Map<String, Long> stats = new HashMap<>();
        for (Object[] result : typeResults) {
            stats.put(((WorkOrder.OrderType) result[0]).name(), (Long) result[1]);
        }
        return stats;
    }

    @Transactional
    public WorkOrder autoGenerateDispatchOrder(Vehicle vehicle, String targetArea) {
        String sourceAreaName = "未知";
        if (vehicle.getParkingLotId() != null) {
            Optional<ParkingLot> lot = parkingLotRepository.findById(vehicle.getParkingLotId());
            if (lot.isPresent()) {
                sourceAreaName = lot.get().getName();
            }
        }
        WorkOrder workOrder = WorkOrder.builder()
                .orderNumber(generateOrderNumber())
                .type(WorkOrder.OrderType.DISPATCH)
                .status(WorkOrder.OrderStatus.PENDING)
                .vehicleId(vehicle.getId())
                .vehicleNumber(vehicle.getVehicleNumber())
                .sourceArea(sourceAreaName)
                .targetArea(targetArea)
                .description("自动调度：将车辆 " + vehicle.getVehicleNumber() + " 调度至 " + targetArea)
                .priority(vehicle.getBatteryLevel() < 20 ? "HIGH" : "NORMAL")
                .build();
        return workOrderRepository.save(workOrder);
    }

    @Transactional
    public WorkOrder autoGenerateBatterySwapOrder(Vehicle vehicle, BatteryStation station) {
        String sourceAreaName = "未知";
        if (vehicle.getParkingLotId() != null) {
            Optional<ParkingLot> lot = parkingLotRepository.findById(vehicle.getParkingLotId());
            if (lot.isPresent()) {
                sourceAreaName = lot.get().getName();
            }
        }
        WorkOrder workOrder = WorkOrder.builder()
                .orderNumber(generateOrderNumber())
                .type(WorkOrder.OrderType.BATTERY_SWAP)
                .status(WorkOrder.OrderStatus.PENDING)
                .vehicleId(vehicle.getId())
                .vehicleNumber(vehicle.getVehicleNumber())
                .sourceArea(sourceAreaName)
                .targetArea(station.getStationName())
                .description("自动生成换电工单：车辆 " + vehicle.getVehicleNumber() + " 电量低，请前往 " + station.getStationName() + " 更换电池")
                .priority("HIGH")
                .build();
        return workOrderRepository.save(workOrder);
    }
}