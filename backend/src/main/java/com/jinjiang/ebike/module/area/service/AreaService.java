package com.jinjiang.ebike.module.area.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.area.dto.AreaSaveRequest;
import com.jinjiang.ebike.module.area.dto.AreaVO;
import com.jinjiang.ebike.module.area.dto.GeoPoint;
import com.jinjiang.ebike.module.area.entity.BizArea;
import com.jinjiang.ebike.module.area.mapper.BizAreaMapper;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;

import tools.jackson.databind.ObjectMapper;

/**
 * F-02 area/station/zone management and GCJ-02 boundary storage.
 */
@Service
public class AreaService {

	private static final Set<String> AREA_TYPES = Set.of("STATION", "PARKING", "NO_PARKING", "CHARGING");

	private static final BigDecimal LNG_MIN = new BigDecimal("-180");

	private static final BigDecimal LNG_MAX = new BigDecimal("180");

	private static final BigDecimal LAT_MIN = new BigDecimal("-90");

	private static final BigDecimal LAT_MAX = new BigDecimal("90");

	private final BizAreaMapper areaMapper;

	private final ObjectMapper objectMapper;

	private final OperationLogService operationLogService;

	public AreaService(BizAreaMapper areaMapper, ObjectMapper objectMapper, OperationLogService operationLogService) {
		this.areaMapper = areaMapper;
		this.objectMapper = objectMapper;
		this.operationLogService = operationLogService;
	}

	public PageResult<AreaVO> list(PageQuery page, String areaType, Integer status, String keyword) {
		if (status != null && status != 0 && status != 1) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "区域状态只能为 0 或 1");
		}
		QueryWrapper<BizArea> query = new QueryWrapper<>();
		String normalizedType = areaType == null ? "" : areaType.trim();
		if (!normalizedType.isEmpty()) {
			query.eq("area_type", normalizedType);
		}
		if (status != null) {
			query.eq("status", status);
		}
		String normalizedKeyword = keyword == null ? "" : keyword.trim();
		if (!normalizedKeyword.isEmpty()) {
			query.like("name", normalizedKeyword);
		}
		long total = this.areaMapper.selectCount(query);
		query.orderByAsc("sort_order").orderByAsc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<AreaVO> list = this.areaMapper.selectList(query).stream().map(this::toVO).toList();
		return PageResult.of(list, total, page);
	}

	public List<AreaVO> listActiveForMap(String areaType) {
		QueryWrapper<BizArea> query = new QueryWrapper<>();
		query.eq("status", 1);
		String normalizedType = areaType == null ? "" : areaType.trim();
		if (!normalizedType.isEmpty()) {
			query.eq("area_type", normalizedType);
		}
		query.orderByAsc("sort_order").orderByAsc("id");
		return this.areaMapper.selectList(query).stream().map(this::toVO).toList();
	}

	@Transactional
	public AreaVO create(AreaSaveRequest request, Long operatorId) {
		ValidatedArea validated = validate(request);
		int status = request.status() == null ? 1 : request.status();
		if (status == 1) {
			validateNoOverlap(request.boundary(), null);
		}
		BizArea area = new BizArea();
		area.setName(validated.name());
		area.setAreaType(validated.areaType());
		area.setBoundaryJson(validated.boundaryJson());
		area.setCenterLng(validated.centerLng());
		area.setCenterLat(validated.centerLat());
		area.setCapacity(request.capacity());
		area.setStatus(status);
		area.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
		area.setCreatedBy(operatorId);
		area.setUpdatedBy(operatorId);
		this.areaMapper.insert(area);
		this.operationLogService.record("AREA", area.getId(), "CREATE", null, String.valueOf(area.getStatus()),
				operatorId, "创建区域：" + area.getName());
		return toVO(area);
	}

	@Transactional
	public AreaVO update(Long id, AreaSaveRequest request, Long operatorId) {
		BizArea existing = this.areaMapper.selectById(id);
		if (existing == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "区域不存在");
		}
		ValidatedArea validated = validate(request);
		int targetStatus = request.status() == null ? (existing.getStatus() == null ? 1 : existing.getStatus())
				: request.status();
		if (targetStatus == 1) {
			validateNoOverlap(request.boundary(), id);
		}
		existing.setName(validated.name());
		existing.setAreaType(validated.areaType());
		existing.setBoundaryJson(validated.boundaryJson());
		existing.setCenterLng(validated.centerLng());
		existing.setCenterLat(validated.centerLat());
		existing.setCapacity(request.capacity());
		if (request.status() != null) {
			existing.setStatus(request.status());
		}
		if (request.sortOrder() != null) {
			existing.setSortOrder(request.sortOrder());
		}
		existing.setUpdatedBy(operatorId);
		this.areaMapper.updateById(existing);
		this.operationLogService.record("AREA", id, "UPDATE", null, String.valueOf(existing.getStatus()), operatorId,
				"更新区域：" + existing.getName());
		return toVO(existing);
	}

	@Transactional
	public AreaVO updateStatus(Long id, Integer status, Long operatorId) {
		if (status == null || (status != 0 && status != 1)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "区域状态只能为 0 或 1");
		}
		BizArea existing = this.areaMapper.selectById(id);
		if (existing == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "区域不存在");
		}
		if (status == 1) {
			validateNoOverlap(parseBoundary(existing.getBoundaryJson()), id);
		}
		BizArea update = new BizArea();
		update.setId(id);
		update.setStatus(status);
		update.setUpdatedBy(operatorId);
		this.areaMapper.updateById(update);
		existing.setStatus(status);
		existing.setUpdatedBy(operatorId);
		this.operationLogService.record("AREA", id, "STATUS", null, String.valueOf(status), operatorId,
				"变更区域状态：" + existing.getName());
		return toVO(existing);
	}

	private void validateNoOverlap(List<GeoPoint> boundary, Long excludeId) {
		QueryWrapper<BizArea> query = new QueryWrapper<>();
		query.eq("status", 1);
		if (excludeId != null) {
			query.ne("id", excludeId);
		}
		for (BizArea other : this.areaMapper.selectList(query)) {
			List<GeoPoint> otherBoundary = parseBoundary(other.getBoundaryJson());
			if (PolygonUtils.polygonsOverlap(boundary, otherBoundary)) {
				throw new BusinessException(ErrorCode.CONFLICT, "区域边界与已有启用区域重叠：" + other.getName());
			}
		}
	}

	public List<GeoPoint> parseBoundary(String boundaryJson) {
		try {
			GeoPoint[] points = this.objectMapper.readValue(boundaryJson, GeoPoint[].class);
			return List.of(points);
		}
		catch (Exception ex) {
			throw new BusinessException(ErrorCode.INTERNAL_ERROR, "区域边界数据格式错误");
		}
	}

	private ValidatedArea validate(AreaSaveRequest request) {
		String name = request.name() == null ? "" : request.name().trim();
		String areaType = request.areaType() == null ? "" : request.areaType().trim();
		if (name.isBlank() || areaType.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "区域名称和类型不能为空");
		}
		if (!AREA_TYPES.contains(areaType)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不支持的区域类型");
		}
		List<GeoPoint> boundary = request.boundary();
		if (boundary == null || boundary.size() < 3) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "边界至少需要 3 个顶点");
		}
		BigDecimal lngSum = BigDecimal.ZERO;
		BigDecimal latSum = BigDecimal.ZERO;
		for (GeoPoint point : boundary) {
			if (point == null || point.lng() == null || point.lat() == null) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "边界顶点不能为空");
			}
			if (point.lng().compareTo(LNG_MIN) < 0 || point.lng().compareTo(LNG_MAX) > 0
					|| point.lat().compareTo(LAT_MIN) < 0 || point.lat().compareTo(LAT_MAX) > 0) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "边界坐标超出有效范围");
			}
			lngSum = lngSum.add(point.lng());
			latSum = latSum.add(point.lat());
		}
		BigDecimal count = BigDecimal.valueOf(boundary.size());
		BigDecimal centerLng = lngSum.divide(count, 7, RoundingMode.HALF_UP);
		BigDecimal centerLat = latSum.divide(count, 7, RoundingMode.HALF_UP);
		try {
			String boundaryJson = this.objectMapper.writeValueAsString(boundary);
			return new ValidatedArea(name, areaType, boundaryJson, centerLng, centerLat);
		}
		catch (Exception ex) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "边界坐标格式错误");
		}
	}

	private AreaVO toVO(BizArea area) {
		return new AreaVO(area.getId(), area.getName(), area.getAreaType(), parseBoundary(area.getBoundaryJson()),
				area.getCenterLng(), area.getCenterLat(), area.getCapacity(), area.getStatus(), area.getSortOrder());
	}

	private record ValidatedArea(String name, String areaType, String boundaryJson, BigDecimal centerLng,
			BigDecimal centerLat) {
	}

}
