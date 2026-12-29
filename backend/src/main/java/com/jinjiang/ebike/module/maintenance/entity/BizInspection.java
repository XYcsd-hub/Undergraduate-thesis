package com.jinjiang.ebike.module.maintenance.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("biz_inspection")
public class BizInspection {

	@TableId(value = "id", type = IdType.AUTO)
	private Long id;

	private Long inspectorId;

	private Long vehicleId;

	private Long areaId;

	private LocalDateTime inspectionTime;

	private String inspectionResult;

	private String issueDescription;

	private Long photoFileId;

	private LocalDateTime createdAt;

	public Long getId() {
		return this.id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Long getInspectorId() {
		return this.inspectorId;
	}

	public void setInspectorId(Long inspectorId) {
		this.inspectorId = inspectorId;
	}

	public Long getVehicleId() {
		return this.vehicleId;
	}

	public void setVehicleId(Long vehicleId) {
		this.vehicleId = vehicleId;
	}

	public Long getAreaId() {
		return this.areaId;
	}

	public void setAreaId(Long areaId) {
		this.areaId = areaId;
	}

	public LocalDateTime getInspectionTime() {
		return this.inspectionTime;
	}

	public void setInspectionTime(LocalDateTime inspectionTime) {
		this.inspectionTime = inspectionTime;
	}

	public String getInspectionResult() {
		return this.inspectionResult;
	}

	public void setInspectionResult(String inspectionResult) {
		this.inspectionResult = inspectionResult;
	}

	public String getIssueDescription() {
		return this.issueDescription;
	}

	public void setIssueDescription(String issueDescription) {
		this.issueDescription = issueDescription;
	}

	public Long getPhotoFileId() {
		return this.photoFileId;
	}

	public void setPhotoFileId(Long photoFileId) {
		this.photoFileId = photoFileId;
	}

	public LocalDateTime getCreatedAt() {
		return this.createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

}
