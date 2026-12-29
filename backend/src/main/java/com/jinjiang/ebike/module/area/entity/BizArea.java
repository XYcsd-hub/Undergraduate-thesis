package com.jinjiang.ebike.module.area.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("biz_area")
public class BizArea {

	@TableId(value = "id", type = IdType.AUTO)
	private Long id;

	private String name;

	private String areaType;

	private String boundaryJson;

	private BigDecimal centerLng;

	private BigDecimal centerLat;

	private Integer capacity;

	private Integer status;

	private Integer sortOrder;

	private Long createdBy;

	private Long updatedBy;

	private LocalDateTime createdAt;

	private LocalDateTime updatedAt;

	public Long getId() {
		return this.id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getName() {
		return this.name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getAreaType() {
		return this.areaType;
	}

	public void setAreaType(String areaType) {
		this.areaType = areaType;
	}

	public String getBoundaryJson() {
		return this.boundaryJson;
	}

	public void setBoundaryJson(String boundaryJson) {
		this.boundaryJson = boundaryJson;
	}

	public BigDecimal getCenterLng() {
		return this.centerLng;
	}

	public void setCenterLng(BigDecimal centerLng) {
		this.centerLng = centerLng;
	}

	public BigDecimal getCenterLat() {
		return this.centerLat;
	}

	public void setCenterLat(BigDecimal centerLat) {
		this.centerLat = centerLat;
	}

	public Integer getCapacity() {
		return this.capacity;
	}

	public void setCapacity(Integer capacity) {
		this.capacity = capacity;
	}

	public Integer getStatus() {
		return this.status;
	}

	public void setStatus(Integer status) {
		this.status = status;
	}

	public Integer getSortOrder() {
		return this.sortOrder;
	}

	public void setSortOrder(Integer sortOrder) {
		this.sortOrder = sortOrder;
	}

	public Long getCreatedBy() {
		return this.createdBy;
	}

	public void setCreatedBy(Long createdBy) {
		this.createdBy = createdBy;
	}

	public Long getUpdatedBy() {
		return this.updatedBy;
	}

	public void setUpdatedBy(Long updatedBy) {
		this.updatedBy = updatedBy;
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
