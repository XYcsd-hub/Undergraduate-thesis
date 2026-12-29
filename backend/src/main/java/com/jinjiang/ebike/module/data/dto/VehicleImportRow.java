package com.jinjiang.ebike.module.data.dto;

import com.alibaba.excel.annotation.ExcelProperty;

public class VehicleImportRow {

	@ExcelProperty("车辆编号")
	private String vehicleNo;

	@ExcelProperty("电池编号(可选)")
	private String batteryNo;

	@ExcelProperty("站点名称(可选)")
	private String areaName;

	public String getVehicleNo() {
		return this.vehicleNo;
	}

	public void setVehicleNo(String vehicleNo) {
		this.vehicleNo = vehicleNo;
	}

	public String getBatteryNo() {
		return this.batteryNo;
	}

	public void setBatteryNo(String batteryNo) {
		this.batteryNo = batteryNo;
	}

	public String getAreaName() {
		return this.areaName;
	}

	public void setAreaName(String areaName) {
		this.areaName = areaName;
	}

}
