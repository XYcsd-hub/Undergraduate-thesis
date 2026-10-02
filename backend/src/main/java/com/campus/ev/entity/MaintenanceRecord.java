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
@Table(name = "maintenance_records")
public class MaintenanceRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long vehicleId;
    private String vehicleNumber;

    @Enumerated(EnumType.STRING)
    private MaintenanceType type;

    private String description;
    private Double cost;
    private String operator;
    private String workshop;

    private LocalDateTime maintenanceDate;
    private LocalDateTime nextMaintenanceDate;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum MaintenanceType {
        REGULAR("定期保养"),
        REPAIR("维修"),
        INSPECTION("年检"),
        BATTERY_REPLACEMENT("电池更换"),
        TIRE_REPLACEMENT("轮胎更换"),
        BRAKE_SERVICE("刹车维修"),
        OTHER("其他");

        private final String description;
        MaintenanceType(String description) {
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
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}