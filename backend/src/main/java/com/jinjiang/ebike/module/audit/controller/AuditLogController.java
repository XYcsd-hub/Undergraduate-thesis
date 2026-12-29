package com.jinjiang.ebike.module.audit.controller;

import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jinjiang.ebike.common.response.ApiResponse;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.common.web.ApiPaths;
import com.jinjiang.ebike.module.maintenance.dto.AuditLogVO;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;

@RestController
@RequestMapping(ApiPaths.API_V1 + "/audit-logs")
public class AuditLogController {

	private final OperationLogService operationLogService;

	public AuditLogController(OperationLogService operationLogService) {
		this.operationLogService = operationLogService;
	}

	@GetMapping
	@PreAuthorize("@permissionService.hasPermission('audit:read')")
	public ApiResponse<PageResult<AuditLogVO>> list(@RequestParam(defaultValue = "1") int page,
			@RequestParam(defaultValue = "20") int size, @RequestParam(required = false) String bizType,
			@RequestParam(required = false) Long bizId, @RequestParam(required = false) Long operatorId,
			@RequestParam(required = false) String action,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
		return ApiResponse.success(this.operationLogService.query(new PageQuery(page, size), bizType, bizId, operatorId,
				action, startTime, endTime));
	}

}
