package com.jinjiang.ebike.module.auth.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.common.response.PageQuery;
import com.jinjiang.ebike.common.response.PageResult;
import com.jinjiang.ebike.module.auth.dto.CreateUserRequest;
import com.jinjiang.ebike.module.auth.dto.RoleVO;
import com.jinjiang.ebike.module.auth.dto.UserVO;
import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.entity.SysUser;
import com.jinjiang.ebike.module.auth.mapper.SysRoleMapper;
import com.jinjiang.ebike.module.auth.mapper.SysUserMapper;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;

/**
 * User administration for F-12: create users, assign roles and toggle account status.
 */
@Service
public class UserAdminService {

	private final SysUserMapper userMapper;

	private final SysRoleMapper roleMapper;

	private final PasswordEncoder passwordEncoder;

	private final OperationLogService operationLogService;

	public UserAdminService(SysUserMapper userMapper, SysRoleMapper roleMapper, PasswordEncoder passwordEncoder,
			OperationLogService operationLogService) {
		this.userMapper = userMapper;
		this.roleMapper = roleMapper;
		this.passwordEncoder = passwordEncoder;
		this.operationLogService = operationLogService;
	}

	public PageResult<UserVO> listUsers(PageQuery page, String keyword, String roleCode, Integer status) {
		if (status != null && status != 0 && status != 1) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "用户状态只能为 0 或 1");
		}
		QueryWrapper<SysUser> query = new QueryWrapper<>();
		String normalizedKeyword = keyword == null ? "" : keyword.trim();
		if (!normalizedKeyword.isEmpty()) {
			query.and(wrapper -> wrapper.like("username", normalizedKeyword)
				.or()
				.like("display_name", normalizedKeyword));
		}
		if (status != null) {
			query.eq("status", status);
		}
		String normalizedRoleCode = roleCode == null ? "" : roleCode.trim();
		if (!normalizedRoleCode.isEmpty()) {
			List<Long> userIds = this.userMapper.selectUserIdsByRoleCode(normalizedRoleCode);
			if (userIds.isEmpty()) {
				return PageResult.of(List.of(), 0L, page);
			}
			query.in("id", userIds);
		}
		long total = this.userMapper.selectCount(query);
		query.orderByAsc("id").last("LIMIT " + page.offset() + ", " + page.size());
		List<SysUser> users = this.userMapper.selectList(query);
		List<UserVO> list = users.stream().map(this::toUserVO).toList();
		return PageResult.of(list, total, page);
	}

	@Transactional
	public UserVO createUser(CreateUserRequest request, Long operatorId) {
		String username = request.username() == null ? "" : request.username().trim();
		String displayName = request.displayName() == null ? "" : request.displayName().trim();
		String rawPassword = request.password() == null ? "" : request.password();
		if (username.isBlank() || displayName.isBlank() || rawPassword.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "用户名、密码和显示名称不能为空");
		}
		if (this.userMapper.selectByUsername(username) != null) {
			throw new BusinessException(ErrorCode.CONFLICT, "用户名已存在");
		}
		List<SysRole> roles = resolveRoles(request.roleIds());
		SysUser user = new SysUser();
		user.setUsername(username);
		user.setPasswordHash(this.passwordEncoder.encode(rawPassword));
		user.setDisplayName(displayName);
		user.setStatus(1);
		this.userMapper.insert(user);
		for (SysRole role : roles) {
			this.userMapper.insertUserRole(user.getId(), role.getId());
		}
		this.operationLogService.record("USER", user.getId(), "CREATE", null, "1", operatorId, "创建用户：" + username);
		return toUserVO(user);
	}

	@Transactional
	public UserVO updateRoles(Long userId, List<Long> roleIds, Long operatorId) {
		SysUser user = this.userMapper.selectById(userId);
		if (user == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
		}
		List<SysRole> roles = resolveRoles(roleIds);
		this.userMapper.deleteUserRoles(userId);
		for (SysRole role : roles) {
			this.userMapper.insertUserRole(userId, role.getId());
		}
		this.operationLogService.record("USER", userId, "UPDATE_ROLES", null, null, operatorId, "更新用户角色：" + roleIds);
		return toUserVO(user);
	}

	@Transactional
	public UserVO updateStatus(Long userId, Integer status, Long operatorId) {
		if (status == null || (status != 0 && status != 1)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "用户状态只能为 0 或 1");
		}
		SysUser user = this.userMapper.selectById(userId);
		if (user == null) {
			throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在");
		}
		SysUser update = new SysUser();
		update.setId(userId);
		update.setStatus(status);
		this.userMapper.updateById(update);
		user.setStatus(status);
		this.operationLogService.record("USER", userId, "STATUS", null, String.valueOf(status), operatorId,
				"变更用户状态：" + user.getUsername());
		return toUserVO(user);
	}

	private List<SysRole> resolveRoles(List<Long> roleIds) {
		if (roleIds == null || roleIds.isEmpty()) {
			return List.of();
		}
		if (roleIds.stream().anyMatch(id -> id == null)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "角色列表包含空值");
		}
		Set<Long> uniqueIds = new LinkedHashSet<>(roleIds);
		List<SysRole> roles = this.roleMapper.selectBatchIds(new ArrayList<>(uniqueIds));
		if (roles.size() != uniqueIds.size()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "存在无效的角色 ID");
		}
		boolean hasInactiveRole = roles.stream().anyMatch(role -> !Integer.valueOf(1).equals(role.getStatus()));
		if (hasInactiveRole) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "不能分配已停用的角色");
		}
		return roles;
	}

	private UserVO toUserVO(SysUser user) {
		List<RoleVO> roles = this.userMapper.selectRolesByUserId(user.getId())
			.stream()
			.map(role -> new RoleVO(role.getId(), role.getCode(), role.getName()))
			.toList();
		return new UserVO(user.getId(), user.getUsername(), user.getDisplayName(), user.getStatus(), roles,
				user.getLastLoginAt());
	}

}
