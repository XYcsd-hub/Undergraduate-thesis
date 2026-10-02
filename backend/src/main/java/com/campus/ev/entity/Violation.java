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
@Table(name = "violations")
public class Violation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String violationNumber;

    private Long vehicleId;
    private String vehicleNumber;

    @Enumerated(EnumType.STRING)
    private ViolationType type;

    private Double latitude;
    private Double longitude;
    private String location;

    private LocalDateTime violationTime;

    @Enumerated(EnumType.STRING)
    private ViolationStatus status;

    private Long workOrderId;
    private String workOrderNumber;

    private String evidence;
    private String description;
    private String handlingResult;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum ViolationType {
        ILLEGAL_PARKING("违规停车"),
        SPEEDING("超速行驶"),
        WRONG_AREA("区域外行驶"),
        RUSHING_RED_LIGHT("闯红灯"),
        TRESPASSING("闯入禁区");

        private final String description;
        ViolationType(String description) {
            this.description = description;
        }
        public String getDescription() {
            return description;
        }
    }

    public enum ViolationStatus {
        DETECTED("已检测"),
        PENDING("待处理"),
        PROCESSING("处理中"),
        RESOLVED("已处理"),
        EXPIRED("已过期");

        private final String description;
        ViolationStatus(String description) {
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
            status = ViolationStatus.DETECTED;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}