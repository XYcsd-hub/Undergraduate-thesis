package com.jinjiang.ebike.module.maintenance.service;

import java.time.LocalDateTime;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.maintenance.dto.BatterySwapCreateRequest;
import com.jinjiang.ebike.module.maintenance.dto.BatterySwapVO;
import com.jinjiang.ebike.module.maintenance.entity.BizBatterySwap;
import com.jinjiang.ebike.module.maintenance.mapper.BizBatterySwapMapper;
import com.jinjiang.ebike.module.vehicle.entity.BizBattery;
import com.jinjiang.ebike.module.vehicle.entity.BizVehicle;
import com.jinjiang.ebike.module.vehicle.mapper.BizBatteryMapper;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

@Service
public class BatterySwapService {

	private final BizBatterySwapMapper swapMapper;

	private final BizVehicleMapper vehicleMapper;

	private final BizBatteryMapper batteryMapper;

	private final BizAreaMapper areaMapper;

	private final OperationLogService operationLogService;

	public BatterySwapService(BizBatterySwapMapper swapMapper, BizVehicleMapper vehicleMapper,
			BizBatteryMapper batteryMapper, BizAreaMapper areaMapper, OperationLogService operationLogService) {
		this.swapMapper = swapMapper;
		this.vehicleMapper = vehicleMapper;
		this.batteryMapper = batteryMapper;
		this.areaMapper = areaMapper;
		this.operationLogService = operationLogService;
	}

	@Transactional
	public BatterySwapVO create(Long operatorId, BatterySwapCreateRequest request) {
		BizVehicle vehicle = this.vehicleMapper.selectById(request.vehicleId());
		if (vehicle == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		if (request.oldBatteryId().equals(request.newBatteryId())) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "更换前后电池不能相同");
		}
		if (this.batteryMapper.selectById(request.oldBatteryId()) == null
				|| this.batteryMapper.selectById(request.newBatteryId()) == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "电池不存在");
		}
		if (!request.oldBatteryId().equals(vehicle.getCurrentBatteryId())) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "原电池与车辆当前电池不一致");
		}
		Long boundCount = this.vehicleMapper
			.selectCount(new QueryWrapper<BizVehicle>().eq("current_battery_id", request.newBatteryId()));
		if (boundCount != null && boundCount > 0) {
			throw new BusinessException(ErrorCode.CONFLICT, "新电池已绑定其他车辆");
		}
		if (request.areaId() != null && this.areaMapper.selectById(request.areaId()) == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "区域不存在");
		}
		LocalDateTime now = LocalDateTime.now();
		BizBatterySwap swap = new BizBatterySwap();
		swap.setVehicleId(request.vehicleId());
		swap.setOldBatteryId(request.oldBatteryId());
		swap.setNewBatteryId(request.newBatteryId());
		swap.setOldBatteryLevel(request.oldBatteryLevel());
		swap.setNewBatteryLevel(request.newBatteryLevel());
		swap.setOperatorId(operatorId);
		swap.setAreaId(request.areaId());
		swap.setLongitude(request.longitude());
		swap.setLatitude(request.latitude());
		swap.setSwapTime(now);
		swap.setRemark(request.remark());
		this.swapMapper.insert(swap);
		UpdateWrapper<BizVehicle> update = new UpdateWrapper<>();
		update.eq("id", request.vehicleId())
			.set("current_battery_id", request.newBatteryId())
			.set("status_updated_at", now);
		if (request.newBatteryLevel() != null) {
			update.set("battery_level", request.newBatteryLevel());
		}
		this.vehicleMapper.update(null, update);
		UpdateWrapper<BizBattery> oldBatteryUpdate = new UpdateWrapper<>();
		oldBatteryUpdate.eq("id", request.oldBatteryId()).set("status", "IDLE");
		if (request.oldBatteryLevel() != null) {
			oldBatteryUpdate.set("battery_level", request.oldBatteryLevel());
		}
		this.batteryMapper.update(null, oldBatteryUpdate);
		UpdateWrapper<BizBattery> newBatteryUpdate = new UpdateWrapper<>();
		newBatteryUpdate.eq("id", request.newBatteryId()).set("status", "IN_USE");
		if (request.newBatteryLevel() != null) {
			newBatteryUpdate.set("battery_level", request.newBatteryLevel());
		}
		this.batteryMapper.update(null, newBatteryUpdate);
		this.operationLogService.record("BATTERY_SWAP", swap.getId(), "CREATE", null, null, operatorId,
				"换电：车辆 " + request.vehicleId() + "，" + request.oldBatteryId() + " -> " + request.newBatteryId());
		return toVO(swap);
	}

	public PageResult<BatterySwapVO> list(PageQuery page, Long vehicleId, String batteryNo, LocalDateTime startTime,
			LocalDateTime endTime) {
		QueryWrapper<BizBatterySwap> query = new QueryWrapper<>();
		if (vehicleId != null) {
			query.eq("vehicle_id", vehicleId);
		}
		String normalizedBatteryNo = batteryNo == null ? "" : batteryNo.trim();
		if (!normalizedBatteryNo.isEmpty()) {
			BizBattery battery = this.batteryMapper
				.selectOne(new QueryWrapper<BizBattery>().eq("battery_no", normalizedBatteryNo).last("LIMIT 1"));
			if (battery == null) {
				return PageResult.of(List.of(), 0L, page);
			}
			query.and(wrapper -> wrapper.eq("old_battery_id", battery.getId())
				.or()
				.eq("new_battery_id", battery.getId()));
		}
		if (startTime != null) {
			query.ge("swap_time", startTime);
		}
		if (endTime != null) {
			query.le("swap_time", endTime);
		}
		long total = this.swapMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<BatterySwapVO> list = this.swapMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	private BatterySwapVO toVO(BizBatterySwap swap) {
		return new BatterySwapVO(swap.getId(), swap.getVehicleId(), swap.getOldBatteryId(), swap.getNewBatteryId(),
				swap.getOldBatteryLevel(), swap.getNewBatteryLevel(), swap.getOperatorId(), swap.getAreaId(),
				swap.getLongitude(), swap.getLatitude(), swap.getSwapTime(), swap.getRemark());
	}

}
