package com.jinjiang.ebike.module.data.dto;

import com.alibaba.excel.annotation.ExcelProperty;

public class UserImportRow {

	@ExcelProperty("用户名")
	private String username;

	@ExcelProperty("姓名")
	private String displayName;

	@ExcelProperty("初始密码")
	private String password;

	@ExcelProperty("角色编码(默认USER)")
	private String roleCode;

	public String getUsername() {
		return this.username;
	}

	public void setUsername(String username) {
		this.username = username;
	}

	public String getDisplayName() {
		return this.displayName;
	}

	public void setDisplayName(String displayName) {
		this.displayName = displayName;
	}

	public String getPassword() {
		return this.password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getRoleCode() {
		return this.roleCode;
	}

	public void setRoleCode(String roleCode) {
		this.roleCode = roleCode;
	}

}
