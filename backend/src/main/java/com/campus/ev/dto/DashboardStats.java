package com.campus.ev.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DashboardStats {
    private Long totalVehicles;
    private Long onlineVehicles;
    private Long activeWorkOrders;
    private Long pendingWorkOrders;
    private Long completedWorkOrdersToday;
    private Long totalBatterySwaps;
    private Long violationCount;
    private Long accidentCount;
    private Long lowBatteryVehicles;
    private Map<String, Long> vehiclesByStatus;
    private Map<String, Long> vehiclesByArea;
    private Map<String, Long> workOrdersByType;
    private Map<String, Long> violationsByType;
}