package com.jinjiang.ebike.module.auth.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.entity.SysUser;
import com.jinjiang.ebike.module.auth.mapper.SysUserMapper;
import com.jinjiang.ebike.security.LoginUser;

/**
 * Loads user, role and permission state used by login and the JWT filter.
 */
@Service
public class UserAuthService {

	private final SysUserMapper userMapper;

	public UserAuthService(SysUserMapper userMapper) {
		this.userMapper = userMapper;
	}

	public SysUser findByUsername(String username) {
		return this.userMapper.selectByUsername(username);
	}

	public LoginUser loadLoginUser(Long userId) {
		SysUser user = this.userMapper.selectById(userId);
		if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
			return null;
		}
		List<SysRole> roles = this.userMapper.selectRolesByUserId(userId);
		List<String> permissions = this.userMapper.selectPermissionCodesByUserId(userId);
		List<LoginUser.RoleInfo> roleInfos = roles.stream()
			.map(role -> new LoginUser.RoleInfo(role.getId(), role.getCode(), role.getName()))
			.toList();
		return new LoginUser(user.getId(), user.getUsername(), user.getDisplayName(), user.getStatus(), roleInfos,
				permissions, user.getLastLoginAt());
	}

}
