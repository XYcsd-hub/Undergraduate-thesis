package com.jinjiang.ebike.module.vehicle.service;

import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;
import com.jinjiang.ebike.module.vehicle.dto.BatteryCreateRequest;
import com.jinjiang.ebike.module.vehicle.dto.BatteryVO;
import com.jinjiang.ebike.module.vehicle.entity.BizBattery;
import com.jinjiang.ebike.module.vehicle.mapper.BizBatteryMapper;

@Service
public class BatteryService {

	public static final List<String> STATUSES = List.of("IDLE", "IN_USE", "CHARGING", "FAULT", "RETIRED");

	private static final String BIZ_TYPE = "BATTERY";

	private final BizBatteryMapper batteryMapper;

	private final OperationLogService operationLogService;

	public BatteryService(BizBatteryMapper batteryMapper, OperationLogService operationLogService) {
		this.batteryMapper = batteryMapper;
		this.operationLogService = operationLogService;
	}

	public PageResult<BatteryVO> list(PageQuery page, String keyword, String status) {
		QueryWrapper<BizBattery> query = new QueryWrapper<>();
		String normalizedKeyword = keyword == null ? "" : keyword.trim();
		if (!normalizedKeyword.isEmpty()) {
			query.like("battery_no", normalizedKeyword);
		}
		String normalizedStatus = status == null ? "" : status.trim().toUpperCase();
		if (!normalizedStatus.isEmpty()) {
			query.eq("status", normalizedStatus);
		}
		long total = this.batteryMapper.selectCount(query);
		query.orderByAsc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<BatteryVO> list = this.batteryMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	@Transactional
	public BatteryVO create(BatteryCreateRequest request) {
		String batteryNo = request.batteryNo() == null ? "" : request.batteryNo().trim();
		if (batteryNo.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "电池编号不能为空");
		}
		Long count = this.batteryMapper.selectCount(new QueryWrapper<BizBattery>().eq("battery_no", batteryNo));
		if (count != null && count > 0) {
			throw new BusinessException(ErrorCode.CONFLICT, "电池编号已存在");
		}
		String status = normalizeStatus(request.status(), "IDLE");
		BizBattery battery = new BizBattery();
		battery.setBatteryNo(batteryNo);
		battery.setStatus(status);
		battery.setBatteryLevel(request.batteryLevel());
		battery.setRemark(request.remark());
		this.batteryMapper.insert(battery);
		this.operationLogService.record(BIZ_TYPE, battery.getId(), "CREATE", null, status, null, "创建电池：" + batteryNo);
		return toVO(battery);
	}

	@Transactional
	public BatteryVO update(Long id, BatteryCreateRequest request) {
		BizBattery existing = this.batteryMapper.selectById(id);
		if (existing == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "电池不存在");
		}
		if (request.status() != null) {
			existing.setStatus(normalizeStatus(request.status(), existing.getStatus()));
		}
		if (request.batteryLevel() != null) {
			existing.setBatteryLevel(request.batteryLevel());
		}
		if (request.remark() != null) {
			existing.setRemark(request.remark());
		}
		this.batteryMapper.updateById(existing);
		this.operationLogService.record(BIZ_TYPE, id, "UPDATE", null, existing.getStatus(), null,
				"更新电池：" + existing.getBatteryNo());
		return toVO(existing);
	}

	private String normalizeStatus(String raw, String fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		String status = raw.trim().toUpperCase();
		if (!STATUSES.contains(status)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "电池状态只能为 IDLE、IN_USE、CHARGING、FAULT 或 RETIRED");
		}
		return status;
	}

	private BatteryVO toVO(BizBattery battery) {
		return new BatteryVO(battery.getId(), battery.getBatteryNo(), battery.getStatus(), battery.getBatteryLevel(),
				battery.getRemark());
	}

}
