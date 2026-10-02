package com.campus.ev.entity;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String vehicleNumber;

    private Long parkingLotId;

    private LocalDateTime deploymentTime;

    @Enumerated(EnumType.STRING)
    private VehicleStatus status;

    private Double latitude;
    private Double longitude;
    private Integer batteryLevel;
    private Integer totalMileage;

    private LocalDateTime lastMaintenanceDate;
    private LocalDateTime nextMaintenanceDate;
    private LocalDateTime lastInspectionDate;
    private LocalDateTime nextInspectionDate;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum VehicleStatus {
        IN_USE("在用"),
        MAINTENANCE("运维"),
        FAULT("故障"),
        SCRAPPED("报废");

        private final String description;
        VehicleStatus(String description) {
            this.description = description;
        }
        public String getDescription() {
            return description;
        }
    }

    @PrePersist
    protected void onCreate() {
        createTime = LocalDateTime.now();
        updateTime = LocalDateTime.now();
        if (status == null) {
            status = VehicleStatus.IN_USE;
        }
        if (batteryLevel == null) {
            batteryLevel = 100;
        }
        if (totalMileage == null) {
            totalMileage = 0;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}