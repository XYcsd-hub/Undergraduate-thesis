package com.jinjiang.ebike.module.auth.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.auth.dto.CreateRoleRequest;
import com.jinjiang.ebike.module.auth.dto.PermissionVO;
import com.jinjiang.ebike.module.auth.dto.RoleDetailVO;
import com.jinjiang.ebike.module.auth.entity.SysPermission;
import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.mapper.SysPermissionMapper;
import com.jinjiang.ebike.module.auth.mapper.SysRoleMapper;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;

/**
 * Role and permission administration for F-12.
 */
@Service
public class RoleAdminService {

	private final SysRoleMapper roleMapper;

	private final SysPermissionMapper permissionMapper;

	private final OperationLogService operationLogService;

	public RoleAdminService(SysRoleMapper roleMapper, SysPermissionMapper permissionMapper,
			OperationLogService operationLogService) {
		this.roleMapper = roleMapper;
		this.permissionMapper = permissionMapper;
		this.operationLogService = operationLogService;
	}

	public PageResult<RoleDetailVO> listRoles(PageQuery page, String keyword) {
		QueryWrapper<SysRole> query = new QueryWrapper<>();
		String normalizedKeyword = keyword == null ? "" : keyword.trim();
		if (!normalizedKeyword.isEmpty()) {
			query.and(wrapper -> wrapper.like("code", normalizedKeyword).or().like("name", normalizedKeyword));
		}
		long total = this.roleMapper.selectCount(query);
		query.orderByAsc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<RoleDetailVO> list = this.roleMapper.selectList(query).stream().map(this::toRoleDetail).toList();
		return PageResult.of(list, total, page);
	}

	public List<PermissionVO> listPermissions(String permissionType) {
		QueryWrapper<SysPermission> query = new QueryWrapper<>();
		String normalizedType = permissionType == null ? "" : permissionType.trim();
		if (!normalizedType.isEmpty()) {
			query.eq("permission_type", normalizedType);
		}
		query.orderByAsc("sort_order").orderByAsc("id");
		return this.permissionMapper.selectList(query)
			.stream()
			.map(permission -> new PermissionVO(permission.getId(), permission.getCode(), permission.getName(),
					permission.getPermissionType(), permission.getParentId(), permission.getRoutePath(),
					permission.getSortOrder(), permission.getStatus()))
			.toList();
	}

	@Transactional
	public RoleDetailVO createRole(CreateRoleRequest request, Long operatorId) {
		String code = request.code() == null ? "" : request.code().trim();
		String name = request.name() == null ? "" : request.name().trim();
		String description = request.description() == null ? null : request.description().trim();
		if (code.isBlank() || name.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "角色编码和名称不能为空");
		}
		if (this.roleMapper.selectByCode(code) != null) {
			throw new BusinessException(ErrorCode.CONFLICT, "角色编码已存在");
		}
		SysRole role = new SysRole();
		role.setCode(code);
		role.setName(name);
		role.setDescription(description);
		role.setStatus(1);
		this.roleMapper.insert(role);
		this.operationLogService.record("ROLE", role.getId(), "CREATE", null, "1", operatorId, "创建角色：" + code);
		return toRoleDetail(role);
	}

	@Transactional
	public RoleDetailVO updatePermissions(Long roleId, List<Long> permissionIds, Long operatorId) {
		SysRole role = this.roleMapper.selectById(roleId);
		if (role == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "角色不存在");
		}
		List<Long> normalizedIds = normalizePermissionIds(permissionIds);
		if (!normalizedIds.isEmpty()) {
			List<SysPermission> permissions = this.permissionMapper.selectBatchIds(new ArrayList<>(normalizedIds));
			if (permissions.size() != normalizedIds.size()) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "存在无效的权限 ID");
			}
			boolean hasInactivePermission = permissions.stream()
				.anyMatch(permission -> !Integer.valueOf(1).equals(permission.getStatus()));
			if (hasInactivePermission) {
				throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不能分配已停用的权限");
			}
		}
		this.roleMapper.deleteRolePermissions(roleId);
		for (Long permissionId : normalizedIds) {
			this.roleMapper.insertRolePermission(roleId, permissionId);
		}
		this.operationLogService.record("ROLE", roleId, "UPDATE_PERMISSIONS", null, null, operatorId,
				"配置角色权限：" + role.getCode() + "，权限数：" + normalizedIds.size());
		return toRoleDetail(role);
	}

	private List<Long> normalizePermissionIds(List<Long> permissionIds) {
		if (permissionIds == null) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "权限列表不能为空");
		}
		if (permissionIds.stream().anyMatch(id -> id == null)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "权限列表包含空值");
		}
		Set<Long> uniqueIds = new LinkedHashSet<>(permissionIds);
		return new ArrayList<>(uniqueIds);
	}

	private RoleDetailVO toRoleDetail(SysRole role) {
		List<Long> permissionIds = this.roleMapper.selectPermissionIdsByRoleId(role.getId());
		return new RoleDetailVO(role.getId(), role.getCode(), role.getName(), role.getDescription(), role.getStatus(),
				permissionIds);
	}

}
