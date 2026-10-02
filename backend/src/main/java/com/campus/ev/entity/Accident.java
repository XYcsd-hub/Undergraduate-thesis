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
@Table(name = "accidents")
public class Accident {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String accidentNumber;

    private Long vehicleId;
    private String vehicleNumber;

    @Enumerated(EnumType.STRING)
    private AccidentType type;

    private Double latitude;
    private Double longitude;
    private String location;

    private LocalDateTime accidentTime;

    @Enumerated(EnumType.STRING)
    private AccidentStatus status;

    private String description;
    private String causeAnalysis;
    private String responsibility;
    private String liabilityPercentage;

    private String damageAssessment;
    private Double estimatedCost;
    private Double actualCost;

    private String insuranceClaimNumber;
    private Boolean insuranceProcessed;

    private Long workOrderId;
    private String handlingResult;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum AccidentType {
        COLLISION("碰撞"),
        TURN_OVER("侧翻"),
        FIRE("自燃"),
        BATTERY_EXPLOSION("电池爆炸"),
        OTHER("其他");

        private final String description;
        AccidentType(String description) {
            this.description = description;
        }
        public String getDescription() {
            return description;
        }
    }

    public enum AccidentStatus {
        REPORTED("已上报"),
        INVESTIGATING("调查中"),
        RESPONSIBILITY_DETERMINED("责任已认定"),
        NEGOTIATING("协商中"),
        RESOLVED("已解决"),
        CLOSED("已结案");

        private final String description;
        AccidentStatus(String description) {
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
            status = AccidentStatus.REPORTED;
        }
        if (insuranceProcessed == null) {
            insuranceProcessed = false;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}