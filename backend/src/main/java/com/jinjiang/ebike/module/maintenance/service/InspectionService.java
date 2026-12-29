package com.jinjiang.ebike.module.maintenance.service;

import java.time.LocalDateTime;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.maintenance.dto.InspectionCreateRequest;
import com.jinjiang.ebike.module.maintenance.dto.InspectionVO;
import com.jinjiang.ebike.module.maintenance.entity.BizInspection;
import com.jinjiang.ebike.module.maintenance.mapper.BizInspectionMapper;
import com.jinjiang.ebike.module.vehicle.mapper.BizVehicleMapper;

@Service
public class InspectionService {

	private final BizInspectionMapper inspectionMapper;

	private final BizVehicleMapper vehicleMapper;

	private final BizAreaMapper areaMapper;

	private final OperationLogService operationLogService;

	public InspectionService(BizInspectionMapper inspectionMapper, BizVehicleMapper vehicleMapper,
			BizAreaMapper areaMapper, OperationLogService operationLogService) {
		this.inspectionMapper = inspectionMapper;
		this.vehicleMapper = vehicleMapper;
		this.areaMapper = areaMapper;
		this.operationLogService = operationLogService;
	}

	@Transactional
	public InspectionVO create(Long inspectorId, InspectionCreateRequest request) {
		if (this.vehicleMapper.selectById(request.vehicleId()) == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "车辆不存在");
		}
		if (request.areaId() != null && this.areaMapper.selectById(request.areaId()) == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "区域不存在");
		}
		String result = request.inspectionResult() == null ? "" : request.inspectionResult().trim().toUpperCase();
		if (!"NORMAL".equals(result) && !"ABNORMAL".equals(result)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "巡检结果只能为 NORMAL 或 ABNORMAL");
		}
		BizInspection inspection = new BizInspection();
		inspection.setInspectorId(inspectorId);
		inspection.setVehicleId(request.vehicleId());
		inspection.setAreaId(request.areaId());
		inspection.setInspectionTime(request.inspectionTime() == null ? LocalDateTime.now() : request.inspectionTime());
		inspection.setInspectionResult(result);
		inspection.setIssueDescription(request.issueDescription());
		inspection.setPhotoFileId(request.photoFileId());
		this.inspectionMapper.insert(inspection);
		this.operationLogService.record("INSPECTION", inspection.getId(), "CREATE", null, result, inspectorId,
				"提交巡检记录：" + result);
		return toVO(inspection);
	}

	public PageResult<InspectionVO> list(PageQuery page, Long vehicleId, Long inspectorId, String result,
			LocalDateTime startTime, LocalDateTime endTime) {
		QueryWrapper<BizInspection> query = new QueryWrapper<>();
		if (vehicleId != null) {
			query.eq("vehicle_id", vehicleId);
		}
		if (inspectorId != null) {
			query.eq("inspector_id", inspectorId);
		}
		String normalizedResult = result == null ? "" : result.trim().toUpperCase();
		if (!normalizedResult.isEmpty()) {
			query.eq("inspection_result", normalizedResult);
		}
		if (startTime != null) {
			query.ge("inspection_time", startTime);
		}
		if (endTime != null) {
			query.le("inspection_time", endTime);
		}
		long total = this.inspectionMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<InspectionVO> list = this.inspectionMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	private InspectionVO toVO(BizInspection inspection) {
		return new InspectionVO(inspection.getId(), inspection.getInspectorId(), inspection.getVehicleId(),
				inspection.getAreaId(), inspection.getInspectionTime(), inspection.getInspectionResult(),
				inspection.getIssueDescription(), inspection.getPhotoFileId());
	}

}
