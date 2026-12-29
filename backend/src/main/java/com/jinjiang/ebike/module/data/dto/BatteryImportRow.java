package com.jinjiang.ebike.module.data.dto;

import com.alibaba.excel.annotation.ExcelProperty;

public class BatteryImportRow {

	@ExcelProperty("电池编号")
	private String batteryNo;

	@ExcelProperty("状态(默认IDLE)")
	private String status;

	@ExcelProperty("电量(0-100，可选)")
	private Integer batteryLevel;

	@ExcelProperty("备注")
	private String remark;

	public String getBatteryNo() {
		return this.batteryNo;
	}

	public void setBatteryNo(String batteryNo) {
		this.batteryNo = batteryNo;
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

	public String getRemark() {
		return this.remark;
	}

	public void setRemark(String remark) {
		this.remark = remark;
	}

}
