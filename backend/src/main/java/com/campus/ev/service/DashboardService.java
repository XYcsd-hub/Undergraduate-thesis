package com.campus.ev.service;

import com.campus.ev.dto.DashboardStats;
import com.campus.ev.entity.*;
import com.campus.ev.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final VehicleRepository vehicleRepository;
    private final WorkOrderRepository workOrderRepository;
    private final BatteryRepository batteryRepository;
    private final ViolationRepository violationRepository;
    private final AccidentRepository accidentRepository;
    private final OperationPersonnelRepository personnelRepository;
    private final ParkingLotRepository parkingLotRepository;

    public DashboardStats getDashboardStats() {
        DashboardStats stats = new DashboardStats();

        stats.setTotalVehicles(vehicleRepository.count());
        stats.setOnlineVehicles(vehicleRepository.countByStatus(Vehicle.VehicleStatus.IN_USE));
        stats.setLowBatteryVehicles((long) vehicleRepository.findLowBatteryVehicles(20).size());

        stats.setActiveWorkOrders(workOrderRepository.countByStatus(WorkOrder.OrderStatus.EXECUTING));
        stats.setPendingWorkOrders(workOrderRepository.countByStatus(WorkOrder.OrderStatus.PENDING) +
                                   workOrderRepository.countByStatus(WorkOrder.OrderStatus.ASSIGNED));

        LocalDateTime todayStart = LocalDateTime.now().withHour(0).withMinute(0).withSecond(0);
        stats.setCompletedWorkOrdersToday(
                workOrderRepository.findByDateRange(todayStart, LocalDateTime.now()).stream()
                        .filter(wo -> wo.getStatus() == WorkOrder.OrderStatus.COMPLETED)
                        .count()
        );

        stats.setTotalBatterySwaps(workOrderRepository.countByType().stream()
                .filter(ot -> ((WorkOrder.OrderType)ot[0]) == WorkOrder.OrderType.BATTERY_SWAP)
                .findFirst()
                .map(ot -> (Long)ot[1])
                .orElse(0L));

        stats.setViolationCount(violationRepository.count());
        stats.setAccidentCount(accidentRepository.count());

        stats.setVehiclesByStatus(getVehiclesByStatus());
        stats.setVehiclesByArea(getVehiclesByArea());
        stats.setWorkOrdersByType(getWorkOrdersByType());
        stats.setViolationsByType(getViolationsByType());

        return stats;
    }

    private Map<String, Long> getVehiclesByStatus() {
        Map<String, Long> map = new HashMap<>();
        for (Vehicle.VehicleStatus status : Vehicle.VehicleStatus.values()) {
            map.put(status.getDescription(), vehicleRepository.countByStatus(status));
        }
        return map;
    }

    private Map<String, Long> getVehiclesByArea() {
        Map<String, Long> map = new HashMap<>();
        List<Object[]> results = vehicleRepository.countByParkingLotIdGroup();
        for (Object[] result : results) {
            Long parkingLotId = (Long) result[0];
            String parkingLotName = "停车点" + parkingLotId;
            if (parkingLotId != null) {
                Optional<ParkingLot> lot = parkingLotRepository.findById(parkingLotId);
                if (lot.isPresent()) {
                    parkingLotName = lot.get().getName();
                }
            }
            map.put(parkingLotName, (Long) result[1]);
        }
        return map;
    }

    private Map<String, Long> getWorkOrdersByType() {
        Map<String, Long> map = new HashMap<>();
        List<Object[]> results = workOrderRepository.countByType();
        for (Object[] result : results) {
            map.put(((WorkOrder.OrderType) result[0]).getDescription(), (Long) result[1]);
        }
        return map;
    }

    private Map<String, Long> getViolationsByType() {
        Map<String, Long> map = new HashMap<>();
        List<Object[]> results = violationRepository.countByType();
        for (Object[] result : results) {
            map.put(((Violation.ViolationType) result[0]).getDescription(), (Long) result[1]);
        }
        return map;
    }

    public Map<String, Object> getAreaAnalysis(String area) {
        Map<String, Object> analysis = new HashMap<>();

        List<Vehicle> areaVehicles;
        try {
            Long parkingLotId = Long.parseLong(area);
            areaVehicles = vehicleRepository.findByParkingLotId(parkingLotId);
        } catch (NumberFormatException e) {
            areaVehicles = Collections.emptyList();
        }
        analysis.put("totalVehicles", areaVehicles.size());
        analysis.put("inUseVehicles", areaVehicles.stream()
                .filter(v -> v.getStatus() == Vehicle.VehicleStatus.IN_USE).count());
        analysis.put("avgBatteryLevel", areaVehicles.stream()
                .mapToInt(v -> v.getBatteryLevel() != null ? v.getBatteryLevel() : 0)
                .average().orElse(0));

        return analysis;
    }

    public Map<String, Object> getTimeAnalysis(LocalDateTime start, LocalDateTime end) {
        Map<String, Object> analysis = new HashMap<>();

        List<WorkOrder> orders = workOrderRepository.findByDateRange(start, end);
        analysis.put("totalWorkOrders", orders.size());
        analysis.put("completedWorkOrders", orders.stream()
                .filter(wo -> wo.getStatus() == WorkOrder.OrderStatus.COMPLETED).count());
        analysis.put("avgCompletionTime", calculateAvgCompletionTime(orders));

        List<Violation> violations = violationRepository.findByDateRange(start, end);
        analysis.put("totalViolations", violations.size());

        return analysis;
    }

    private Double calculateAvgCompletionTime(List<WorkOrder> orders) {
        List<Long> completionTimes = orders.stream()
                .filter(wo -> wo.getCompletedTime() != null && wo.getAssignedTime() != null)
                .map(wo -> java.time.Duration.between(wo.getAssignedTime(), wo.getCompletedTime()).toMinutes())
                .collect(Collectors.toList());
        return completionTimes.stream().mapToLong(Long::longValue).average().orElse(0);
    }

    public Map<String, Object> predictDemand(String area, int hoursAhead) {
        Map<String, Object> prediction = new HashMap<>();

        List<Vehicle> areaVehicles;
        try {
            Long parkingLotId = Long.parseLong(area);
            areaVehicles = vehicleRepository.findByParkingLotId(parkingLotId);
        } catch (NumberFormatException e) {
            areaVehicles = Collections.emptyList();
        }
        List<Vehicle> lowBattery = areaVehicles.stream()
                .filter(v -> v.getBatteryLevel() < 30)
                .collect(Collectors.toList());

        prediction.put("area", area);
        prediction.put("hoursAhead", hoursAhead);
        prediction.put("currentDemand", areaVehicles.size() * 0.8);
        prediction.put("predictedDemand", areaVehicles.size() * 0.8 * (1 + hoursAhead * 0.05));
        prediction.put("lowBatteryCount", lowBattery.size());
        prediction.put("recommendation", lowBattery.size() > areaVehicles.size() * 0.3 ?
                "建议调配更多满电车辆" : "车辆数量充足");

        return prediction;
    }
}