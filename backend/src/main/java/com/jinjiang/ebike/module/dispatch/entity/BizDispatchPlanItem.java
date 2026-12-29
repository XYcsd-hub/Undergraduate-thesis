package com.jinjiang.ebike.module.dispatch.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("biz_dispatch_plan_item")
public class BizDispatchPlanItem {

	@TableId(value = "id", type = IdType.AUTO)
	private Long id;

	private Long planId;

	private Long fromAreaId;

	private Long toAreaId;

	private Long vehicleId;

	private String reason;

	private Integer sortOrder;

	private LocalDateTime createdAt;

	public Long getId() {
		return this.id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Long getPlanId() {
		return this.planId;
	}

	public void setPlanId(Long planId) {
		this.planId = planId;
	}

	public Long getFromAreaId() {
		return this.fromAreaId;
	}

	public void setFromAreaId(Long fromAreaId) {
		this.fromAreaId = fromAreaId;
	}

	public Long getToAreaId() {
		return this.toAreaId;
	}

	public void setToAreaId(Long toAreaId) {
		this.toAreaId = toAreaId;
	}

	public Long getVehicleId() {
		return this.vehicleId;
	}

	public void setVehicleId(Long vehicleId) {
		this.vehicleId = vehicleId;
	}

	public String getReason() {
		return this.reason;
	}

	public void setReason(String reason) {
		this.reason = reason;
	}

	public Integer getSortOrder() {
		return this.sortOrder;
	}

	public void setSortOrder(Integer sortOrder) {
		this.sortOrder = sortOrder;
	}

	public LocalDateTime getCreatedAt() {
		return this.createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

}
