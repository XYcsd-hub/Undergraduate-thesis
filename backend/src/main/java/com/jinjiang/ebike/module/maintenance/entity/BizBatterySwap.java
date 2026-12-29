package com.jinjiang.ebike.module.maintenance.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("biz_battery_swap")
public class BizBatterySwap {

	@TableId(value = "id", type = IdType.AUTO)
	private Long id;

	private Long vehicleId;

	private Long oldBatteryId;

	private Long newBatteryId;

	private Integer oldBatteryLevel;

	private Integer newBatteryLevel;

	private Long operatorId;

	private Long areaId;

	private BigDecimal longitude;

	private BigDecimal latitude;

	private LocalDateTime swapTime;

	private String remark;

	private LocalDateTime createdAt;

	public Long getId() {
		return this.id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Long getVehicleId() {
		return this.vehicleId;
	}

	public void setVehicleId(Long vehicleId) {
		this.vehicleId = vehicleId;
	}

	public Long getOldBatteryId() {
		return this.oldBatteryId;
	}

	public void setOldBatteryId(Long oldBatteryId) {
		this.oldBatteryId = oldBatteryId;
	}

	public Long getNewBatteryId() {
		return this.newBatteryId;
	}

	public void setNewBatteryId(Long newBatteryId) {
		this.newBatteryId = newBatteryId;
	}

	public Integer getOldBatteryLevel() {
		return this.oldBatteryLevel;
	}

	public void setOldBatteryLevel(Integer oldBatteryLevel) {
		this.oldBatteryLevel = oldBatteryLevel;
	}

	public Integer getNewBatteryLevel() {
		return this.newBatteryLevel;
	}

	public void setNewBatteryLevel(Integer newBatteryLevel) {
		this.newBatteryLevel = newBatteryLevel;
	}

	public Long getOperatorId() {
		return this.operatorId;
	}

	public void setOperatorId(Long operatorId) {
		this.operatorId = operatorId;
	}

	public Long getAreaId() {
		return this.areaId;
	}

	public void setAreaId(Long areaId) {
		this.areaId = areaId;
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

	public LocalDateTime getSwapTime() {
		return this.swapTime;
	}

	public void setSwapTime(LocalDateTime swapTime) {
		this.swapTime = swapTime;
	}

	public String getRemark() {
		return this.remark;
	}

	public void setRemark(String remark) {
		this.remark = remark;
	}

	public LocalDateTime getCreatedAt() {
		return this.createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

}
