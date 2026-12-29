package com.jinjiang.ebike.module.data.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.module.maintenance.service.OperationLogService;

/**
 * Clears business/demo tables so a demo dataset can be rebuilt from a clean state (Q-18 /
 * T-055). System users, roles and permissions are preserved.
 */
@Service
public class DemoDataService {

	private final JdbcTemplate jdbcTemplate;

	private final OperationLogService operationLogService;

	public DemoDataService(JdbcTemplate jdbcTemplate, OperationLogService operationLogService) {
		this.jdbcTemplate = jdbcTemplate;
		this.operationLogService = operationLogService;
	}

	@Transactional
	public void reset(Long operatorId) {
		for (String table : new String[] { "biz_dispatch_task", "biz_dispatch_plan_item", "biz_dispatch_plan",
				"biz_operation_log", "biz_alert", "biz_battery_swap", "biz_work_order", "biz_inspection",
				"biz_fault_report", "biz_rental", "biz_reservation", "biz_vehicle", "biz_battery", "biz_area" }) {
			this.jdbcTemplate.update("DELETE FROM " + table);
		}
		this.operationLogService.record("SYSTEM", 0L, "DEMO_RESET", null, null, operatorId, "重置演示业务数据");
	}

}
