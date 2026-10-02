package com.campus.ev.entity;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "operation_personnel")
public class OperationPersonnel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String phone;

    private String employeeNumber;

    private String operationArea;

    @Enumerated(EnumType.STRING)
    private PersonnelStatus status;

    private String shiftSchedule;

    private LocalDate joinDate;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public enum PersonnelStatus {
        AVAILABLE("空闲"),
        BUSY("忙碌"),
        OFF_DUTY("下班"),
        ON_LEAVE("请假");

        private final String description;
        PersonnelStatus(String description) {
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
            status = PersonnelStatus.AVAILABLE;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updateTime = LocalDateTime.now();
    }
}