package com.campus.ev.entity;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import javax.persistence.*;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "work_orders")
public class WorkOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String orderNumber;

    @Enumerated(EnumType.STRING)
    private OrderType type;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    private Long vehicleId;
    private String vehicleNumber;

    private Long personnelId;
    private String personnelName;

    private String sourceArea;
    private String targetArea;

    private String description;
    private String priority;

    private LocalDateTime assignedTime;
    private LocalDateTime acceptedTime;
    private LocalDateTime executionStartTime;
    private LocalDateTime executionEndTime;
    private LocalDateTime completedTime;

    private String exceptionReason;
    private String evaluation;
    private Integer rating;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum OrderType {
        DISPATCH("调度"),
        BATTERY_SWAP("换电"),
        MAINTENANCE("维保"),
        VIOLATION("违规处理"),
        REPAIR("维修"),
        INSPECTION("年检");

        private final String description;
        OrderType(String description) {
            this.description = description;
        }
        public String getDescription() {
            return description;
        }
    }

    public enum OrderStatus {
        PENDING("待派单"),
        ASSIGNED("已派单"),
        ACCEPTED("已接单"),
        EXECUTING("执行中"),
        COMPLETED("已完成"),
        EXCEPTION("异常"),
        CANCELLED("已取消");

        private final String description;
        OrderStatus(String description) {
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
            status = OrderStatus.PENDING;
        }
        if (priority == null) {
            priority = "NORMAL";
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}