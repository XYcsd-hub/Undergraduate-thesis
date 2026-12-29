package com.jinjiang.ebike.module.maintenance.service;

import java.time.LocalDateTime;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;

import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.maintenance.dto.AuditLogVO;
import com.jinjiang.ebike.module.maintenance.entity.BizOperationLog;
import com.jinjiang.ebike.module.maintenance.mapper.BizOperationLogMapper;

@Service
public class OperationLogService {

	private final BizOperationLogMapper operationLogMapper;

	public OperationLogService(BizOperationLogMapper operationLogMapper) {
		this.operationLogMapper = operationLogMapper;
	}

	public void record(String bizType, Long bizId, String action, String fromStatus, String toStatus, Long operatorId,
			String remark) {
		BizOperationLog log = new BizOperationLog();
		log.setBizType(bizType);
		log.setBizId(bizId);
		log.setAction(action);
		log.setFromStatus(fromStatus);
		log.setToStatus(toStatus);
		log.setOperatorId(operatorId);
		log.setRemark(remark);
		this.operationLogMapper.insert(log);
	}

	public List<BizOperationLog> list(String bizType, Long bizId) {
		return this.operationLogMapper.selectList(new QueryWrapper<BizOperationLog>().eq("biz_type", bizType)
			.eq("biz_id", bizId)
			.orderByAsc("created_at")
			.orderByAsc("id"));
	}

	public PageResult<AuditLogVO> query(PageQuery page, String bizType, Long bizId, Long operatorId, String action,
			LocalDateTime startTime, LocalDateTime endTime) {
		QueryWrapper<BizOperationLog> query = new QueryWrapper<>();
		String normalizedType = bizType == null ? "" : bizType.trim().toUpperCase();
		if (!normalizedType.isEmpty()) {
			query.eq("biz_type", normalizedType);
		}
		if (bizId != null) {
			query.eq("biz_id", bizId);
		}
		if (operatorId != null) {
			query.eq("operator_id", operatorId);
		}
		String normalizedAction = action == null ? "" : action.trim().toUpperCase();
		if (!normalizedAction.isEmpty()) {
			query.eq("action", normalizedAction);
		}
		if (startTime != null) {
			query.ge("created_at", startTime);
		}
		if (endTime != null) {
			query.le("created_at", endTime);
		}
		long total = this.operationLogMapper.selectCount(query);
		query.orderByDesc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<AuditLogVO> list = this.operationLogMapper.selectList(query)
			.stream()
			.map(log -> new AuditLogVO(log.getId(), log.getBizType(), log.getBizId(), log.getAction(),
					log.getFromStatus(), log.getToStatus(), log.getOperatorId(), log.getRemark(), log.getCreatedAt()))
			.toList();
		return PageResult.of(list, total, page);
	}

}
