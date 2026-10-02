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
@Table(name = "battery_stations")
public class BatteryStation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String stationName;

    private String stationCode;

    private Double latitude;
    private Double longitude;

    private String address;

    private Integer totalSlots;
    private Integer availableSlots;
    private Integer chargingSlots;

    private Integer totalBatteries;
    private Integer availableBatteries;

    @Enumerated(EnumType.STRING)
    private StationStatus status;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum StationStatus {
        NORMAL("正常"),
        MAINTENANCE("维护中"),
        FULL("满载"),
        CLOSED("关闭");

        private final String description;
        StationStatus(String description) {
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
            status = StationStatus.NORMAL;
        }
        if (availableSlots == null) {
            availableSlots = totalSlots;
        }
        if (availableBatteries == null) {
            availableBatteries = totalBatteries;
        }
        if (chargingSlots == null) {
            chargingSlots = 0;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}