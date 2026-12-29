package com.jinjiang.ebike.module.rental.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("biz_rental")
public class BizRental {

	@TableId(value = "id", type = IdType.AUTO)
	private Long id;

	private Long userId;

	private Long vehicleId;

	private Long reservationId;

	private Long startAreaId;

	private BigDecimal startLng;

	private BigDecimal startLat;

	private LocalDateTime startTime;

	private Long endAreaId;

	private BigDecimal endLng;

	private BigDecimal endLat;

	private LocalDateTime endTime;

	private String status;

	private Long activeVehicleId;

	private LocalDateTime createdAt;

	private LocalDateTime updatedAt;

	public Long getId() {
		return this.id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Long getUserId() {
		return this.userId;
	}

	public void setUserId(Long userId) {
		this.userId = userId;
	}

	public Long getVehicleId() {
		return this.vehicleId;
	}

	public void setVehicleId(Long vehicleId) {
		this.vehicleId = vehicleId;
	}

	public Long getReservationId() {
		return this.reservationId;
	}

	public void setReservationId(Long reservationId) {
		this.reservationId = reservationId;
	}

	public Long getStartAreaId() {
		return this.startAreaId;
	}

	public void setStartAreaId(Long startAreaId) {
		this.startAreaId = startAreaId;
	}

	public BigDecimal getStartLng() {
		return this.startLng;
	}

	public void setStartLng(BigDecimal startLng) {
		this.startLng = startLng;
	}

	public BigDecimal getStartLat() {
		return this.startLat;
	}

	public void setStartLat(BigDecimal startLat) {
		this.startLat = startLat;
	}

	public LocalDateTime getStartTime() {
		return this.startTime;
	}

	public void setStartTime(LocalDateTime startTime) {
		this.startTime = startTime;
	}

	public Long getEndAreaId() {
		return this.endAreaId;
	}

	public void setEndAreaId(Long endAreaId) {
		this.endAreaId = endAreaId;
	}

	public BigDecimal getEndLng() {
		return this.endLng;
	}

	public void setEndLng(BigDecimal endLng) {
		this.endLng = endLng;
	}

	public BigDecimal getEndLat() {
		return this.endLat;
	}

	public void setEndLat(BigDecimal endLat) {
		this.endLat = endLat;
	}

	public LocalDateTime getEndTime() {
		return this.endTime;
	}

	public void setEndTime(LocalDateTime endTime) {
		this.endTime = endTime;
	}

	public String getStatus() {
		return this.status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public Long getActiveVehicleId() {
		return this.activeVehicleId;
	}

	public void setActiveVehicleId(Long activeVehicleId) {
		this.activeVehicleId = activeVehicleId;
	}

	public LocalDateTime getCreatedAt() {
		return this.createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

	public LocalDateTime getUpdatedAt() {
		return this.updatedAt;
	}

	public void setUpdatedAt(LocalDateTime updatedAt) {
		this.updatedAt = updatedAt;
	}

}
