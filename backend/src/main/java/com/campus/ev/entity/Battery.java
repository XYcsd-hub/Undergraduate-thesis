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
@Table(name = "batteries")
public class Battery {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String batteryNumber;

    private String batteryModel;

    private Integer totalChargeCycles;
    private Integer usedChargeCycles;

    @Enumerated(EnumType.STRING)
    private BatteryHealthStatus healthStatus;

    private Double healthPercentage;

    private Long currentVehicleId;
    private String currentVehicleNumber;

    private Long stationId;
    private String stationName;

    private LocalDateTime lastSwapTime;
    private LocalDateTime nextEstimatedSwapTime;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum BatteryHealthStatus {
        GOOD("良好"),
        FAIR("一般"),
        POOR("较差"),
        CRITICAL("严重老化");

        private final String description;
        BatteryHealthStatus(String description) {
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
        if (usedChargeCycles == null) {
            usedChargeCycles = 0;
        }
        if (healthStatus == null) {
            healthStatus = BatteryHealthStatus.GOOD;
        }
        if (healthPercentage == null) {
            healthPercentage = 100.0;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}