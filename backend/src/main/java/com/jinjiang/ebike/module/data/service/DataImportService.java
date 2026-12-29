package com.jinjiang.ebike.module.data.service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.alibaba.excel.EasyExcel;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.entity.SysUser;
import com.jinjiang.ebike.module.auth.mapper.SysRoleMapper;
import com.jinjiang.ebike.module.auth.mapper.SysUserMapper;
import com.jinjiang.ebike.module.area.entity.BizArea;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.data.dto.BatteryImportRow;
import com.jinjiang.ebike.module.data.dto.ImportErrorVO;
import com.jinjiang.ebike.module.data.dto.ImportResultVO;
import com.jinjiang.ebike.module.data.dto.UserImportRow;
import com.jinjiang.ebike.module.data.dto.VehicleImportRow;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;
import com.jinjiang.ebike.module.vehicle.entity.BizBattery;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizBatteryMapper;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;
import com.jinjiang.ebike.module.vehicle.service.BatteryService;

/**
 * Excel template download and batch import for vehicles, users and batteries (Q-18,
 * ADR-014). Each row is validated and imported independently; failures are reported by
 * row number without rolling back valid rows.
 */
@Service
public class DataImportService {

	private static final int MAX_ROWS = 5000;

	private final BizVehicleMapper vehicleMapper;

	private final BizBatteryMapper batteryMapper;

	private final BizAreaMapper areaMapper;

	private final SysUserMapper userMapper;

	private final SysRoleMapper roleMapper;

	private final PasswordEncoder passwordEncoder;

	private final OperationLogService operationLogService;

	public DataImportService(BizVehicleMapper vehicleMapper, BizBatteryMapper batteryMapper, BizAreaMapper areaMapper,
			SysUserMapper userMapper, SysRoleMapper roleMapper, PasswordEncoder passwordEncoder,
			OperationLogService operationLogService) {
		this.vehicleMapper = vehicleMapper;
		this.batteryMapper = batteryMapper;
		this.areaMapper = areaMapper;
		this.userMapper = userMapper;
		this.roleMapper = roleMapper;
		this.passwordEncoder = passwordEncoder;
		this.operationLogService = operationLogService;
	}

	public byte[] template(String type, Long operatorId) {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		if ("vehicle".equals(type)) {
			EasyExcel.write(output, VehicleImportRow.class).sheet("车辆导入模板").doWrite(List.of());
		}
		else if ("user".equals(type)) {
			EasyExcel.write(output, UserImportRow.class).sheet("用户导入模板").doWrite(List.of());
		}
		else if ("battery".equals(type)) {
			EasyExcel.write(output, BatteryImportRow.class).sheet("电池导入模板").doWrite(List.of());
		}
		else {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的导入类型");
		}
		return output.toByteArray();
	}

	public ImportResultVO importVehicles(InputStream inputStream, Long operatorId) {
		List<VehicleImportRow> rows = readRows(inputStream, VehicleImportRow.class);
		List<ImportErrorVO> errors = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		int success = 0;
		for (int i = 0; i < rows.size(); i++) {
			int rowNumber = i + 2;
			VehicleImportRow row = rows.get(i);
			try {
				String vehicleNo = trim(row.getVehicleNo());
				if (vehicleNo.isBlank() || vehicleNo.length() > 32) {
					throw new IllegalArgumentException("车辆编号不能为空且长度不超过 32");
				}
				if (!seen.add(vehicleNo)) {
					throw new IllegalArgumentException("车辆编号在文件中重复");
				}
				Long count = this.vehicleMapper.selectCount(new QueryWrapper<BizVehicle>().eq("vehicle_no", vehicleNo));
				if (count != null && count > 0) {
					throw new IllegalArgumentException("车辆编号已存在");
				}
				Long batteryId = null;
				String batteryNo = trim(row.getBatteryNo());
				if (!batteryNo.isBlank()) {
					BizBattery battery = this.batteryMapper
						.selectOne(new QueryWrapper<BizBattery>().eq("battery_no", batteryNo).last("LIMIT 1"));
					if (battery == null) {
						throw new IllegalArgumentException("电池编号不存在：" + batteryNo);
					}
					Long bound = this.vehicleMapper
						.selectCount(new QueryWrapper<BizVehicle>().eq("current_battery_id", battery.getId()));
					if (bound != null && bound > 0) {
						throw new IllegalArgumentException("电池已绑定其他车辆：" + batteryNo);
					}
					batteryId = battery.getId();
				}
				Long areaId = null;
				String areaName = trim(row.getAreaName());
				if (!areaName.isBlank()) {
					BizArea area = this.areaMapper
						.selectOne(new QueryWrapper<BizArea>().eq("name", areaName).eq("status", 1).last("LIMIT 1"));
					if (area == null) {
						throw new IllegalArgumentException("站点/区域不存在：" + areaName);
					}
					areaId = area.getId();
				}
				BizVehicle vehicle = new BizVehicle();
				vehicle.setVehicleNo(vehicleNo);
				vehicle.setCurrentBatteryId(batteryId);
				vehicle.setCurrentAreaId(areaId);
				vehicle.setStatus("AVAILABLE");
				vehicle.setFaultFlag(0);
				vehicle.setStatusUpdatedAt(LocalDateTime.now());
				this.vehicleMapper.insert(vehicle);
				success++;
			}
			catch (IllegalArgumentException ex) {
				errors.add(new ImportErrorVO(rowNumber, ex.getMessage()));
			}
		}
		this.operationLogService.record("IMPORT", 0L, "IMPORT_VEHICLE", null, null, operatorId,
				"导入车辆：总数 " + rows.size() + "，成功 " + success + "，失败 " + errors.size());
		return new ImportResultVO(rows.size(), success, errors.size(), errors);
	}

	public ImportResultVO importBatteries(InputStream inputStream, Long operatorId) {
		List<BatteryImportRow> rows = readRows(inputStream, BatteryImportRow.class);
		List<ImportErrorVO> errors = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		int success = 0;
		for (int i = 0; i < rows.size(); i++) {
			int rowNumber = i + 2;
			BatteryImportRow row = rows.get(i);
			try {
				String batteryNo = trim(row.getBatteryNo());
				if (batteryNo.isBlank() || batteryNo.length() > 32) {
					throw new IllegalArgumentException("电池编号不能为空且长度不超过 32");
				}
				if (!seen.add(batteryNo)) {
					throw new IllegalArgumentException("电池编号在文件中重复");
				}
				Long count = this.batteryMapper.selectCount(new QueryWrapper<BizBattery>().eq("battery_no", batteryNo));
				if (count != null && count > 0) {
					throw new IllegalArgumentException("电池编号已存在");
				}
				String status = trim(row.getStatus()).toUpperCase();
				if (status.isBlank()) {
					status = "IDLE";
				}
				if (!BatteryService.STATUSES.contains(status)) {
					throw new IllegalArgumentException("电池状态只能为 IDLE、IN_USE、CHARGING、FAULT 或 RETIRED");
				}
				if (row.getBatteryLevel() != null && (row.getBatteryLevel() < 0 || row.getBatteryLevel() > 100)) {
					throw new IllegalArgumentException("电量必须在 0-100");
				}
				BizBattery battery = new BizBattery();
				battery.setBatteryNo(batteryNo);
				battery.setStatus(status);
				battery.setBatteryLevel(row.getBatteryLevel());
				battery.setRemark(row.getRemark());
				this.batteryMapper.insert(battery);
				success++;
			}
			catch (IllegalArgumentException ex) {
				errors.add(new ImportErrorVO(rowNumber, ex.getMessage()));
			}
		}
		this.operationLogService.record("IMPORT", 0L, "IMPORT_BATTERY", null, null, operatorId,
				"导入电池：总数 " + rows.size() + "，成功 " + success + "，失败 " + errors.size());
		return new ImportResultVO(rows.size(), success, errors.size(), errors);
	}

	public ImportResultVO importUsers(InputStream inputStream, Long operatorId) {
		List<UserImportRow> rows = readRows(inputStream, UserImportRow.class);
		List<ImportErrorVO> errors = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		int success = 0;
		for (int i = 0; i < rows.size(); i++) {
			int rowNumber = i + 2;
			UserImportRow row = rows.get(i);
			try {
				String username = trim(row.getUsername());
				if (username.length() < 2 || username.length() > 50) {
					throw new IllegalArgumentException("用户名长度需在 2-50 之间");
				}
				if (!seen.add(username)) {
					throw new IllegalArgumentException("用户名在文件中重复");
				}
				if (this.userMapper.selectByUsername(username) != null) {
					throw new IllegalArgumentException("用户名已存在");
				}
				String password = row.getPassword() == null ? "" : row.getPassword();
				if (password.length() < 6 || password.length() > 64) {
					throw new IllegalArgumentException("初始密码长度需在 6-64 之间");
				}
				String displayName = trim(row.getDisplayName());
				if (displayName.isBlank()) {
					displayName = username;
				}
				String roleCode = trim(row.getRoleCode()).toUpperCase();
				if (roleCode.isBlank()) {
					roleCode = "USER";
				}
				SysRole role = this.roleMapper.selectByCode(roleCode);
				if (role == null || !Integer.valueOf(1).equals(role.getStatus())) {
					throw new IllegalArgumentException("角色不存在或已停用：" + roleCode);
				}
				SysUser user = new SysUser();
				user.setUsername(username);
				user.setPasswordHash(this.passwordEncoder.encode(password));
				user.setDisplayName(displayName);
				user.setStatus(1);
				this.userMapper.insert(user);
				this.userMapper.insertUserRole(user.getId(), role.getId());
				success++;
			}
			catch (IllegalArgumentException ex) {
				errors.add(new ImportErrorVO(rowNumber, ex.getMessage()));
			}
		}
		this.operationLogService.record("IMPORT", 0L, "IMPORT_USER", null, null, operatorId,
				"导入用户：总数 " + rows.size() + "，成功 " + success + "，失败 " + errors.size());
		return new ImportResultVO(rows.size(), success, errors.size(), errors);
	}

	private <T> List<T> readRows(InputStream inputStream, Class<T> clazz) {
		if (inputStream == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "导入文件不能为空");
		}
		try {
			List<T> rows = EasyExcel.read(inputStream).head(clazz).sheet().doReadSync();
			if (rows == null) {
				return List.of();
			}
			if (rows.size() > MAX_ROWS) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "单次导入不能超过 " + MAX_ROWS + " 行");
			}
			return rows;
		}
		catch (BusinessException ex) {
			throw ex;
		}
		catch (Exception ex) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Excel 文件解析失败，请使用模板导入");
		}
	}

	private String trim(String value) {
		return value == null ? "" : value.trim();
	}

}
