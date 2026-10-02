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
@Table(name = "geofences")
public class Geofence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    private GeofenceType type;

    private String coordinates;

    private Double centerLatitude;
    private Double centerLongitude;
    private Double radius;

    private String color;
    private String description;

    private Integer vehicleCount;
    private Integer violationCount;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum GeofenceType {
        PARKING_ALLOWED("可停车区"),
        PARKING_FORBIDDEN("禁停区"),
        RECOMMENDED_RETURN("推荐还车点"),
        SLOW_ZONE("缓行区"),
        EXCLUSIVE_AREA("专属区域");

        private final String description;
        GeofenceType(String description) {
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
        if (vehicleCount == null) {
            vehicleCount = 0;
        }
        if (violationCount == null) {
            violationCount = 0;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}