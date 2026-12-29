package com.jinjiang.ebike.module.vehicle.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("biz_vehicle")
public class BizVehicle {

	@TableId(value = "id", type = IdType.AUTO)
	private Long id;

	private String vehicleNo;

	private Long currentBatteryId;

	private Long currentAreaId;

	private String status;

	private Integer batteryLevel;

	private BigDecimal longitude;

	private BigDecimal latitude;

	private LocalDateTime locationUpdatedAt;

	private String dataSource;

	private Integer faultFlag;

	private String faultCode;

	private LocalDateTime statusUpdatedAt;

	private LocalDateTime createdAt;

	private LocalDateTime updatedAt;

	public Long getId() {
		return this.id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getVehicleNo() {
		return this.vehicleNo;
	}

	public void setVehicleNo(String vehicleNo) {
		this.vehicleNo = vehicleNo;
	}

	public Long getCurrentBatteryId() {
		return this.currentBatteryId;
	}

	public void setCurrentBatteryId(Long currentBatteryId) {
		this.currentBatteryId = currentBatteryId;
	}

	public Long getCurrentAreaId() {
		return this.currentAreaId;
	}

	public void setCurrentAreaId(Long currentAreaId) {
		this.currentAreaId = currentAreaId;
	}

	public String getStatus() {
		return this.status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public Integer getBatteryLevel() {
		return this.batteryLevel;
	}

	public void setBatteryLevel(Integer batteryLevel) {
		this.batteryLevel = batteryLevel;
	}

	public BigDecimal getLongitude() {
		return this.longitude;
	}

	public void setLongitude(BigDecimal longitude) {
		this.longitude = longitude;
	}

	public BigDecimal getLatitude() {
		return this.latitude;
	}

	public void setLatitude(BigDecimal latitude) {
		this.latitude = latitude;
	}

	public LocalDateTime getLocationUpdatedAt() {
		return this.locationUpdatedAt;
	}

	public void setLocationUpdatedAt(LocalDateTime locationUpdatedAt) {
		this.locationUpdatedAt = locationUpdatedAt;
	}

	public String getDataSource() {
		return this.dataSource;
	}

	public void setDataSource(String dataSource) {
		this.dataSource = dataSource;
	}

	public Integer getFaultFlag() {
		return this.faultFlag;
	}

	public void setFaultFlag(Integer faultFlag) {
		this.faultFlag = faultFlag;
	}

	public String getFaultCode() {
		return this.faultCode;
	}

	public void setFaultCode(String faultCode) {
		this.faultCode = faultCode;
	}

	public LocalDateTime getStatusUpdatedAt() {
		return this.statusUpdatedAt;
	}

	public void setStatusUpdatedAt(LocalDateTime statusUpdatedAt) {
		this.statusUpdatedAt = statusUpdatedAt;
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
