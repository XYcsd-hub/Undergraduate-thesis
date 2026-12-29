package com.jinjiang.ebike.module.auth.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.common.exception.BusinessException;
import com.jinjiang.ebike.common.response.ErrorCode;
import com.jinjiang.ebike.module.auth.dto.CurrentUserResponse;
import com.jinjiang.ebike.module.auth.dto.LoginRequest;
import com.jinjiang.ebike.module.auth.dto.LoginResponse;
import com.jinjiang.ebike.module.auth.dto.RegisterRequest;
import com.jinjiang.ebike.module.auth.dto.RoleVO;
import com.jinjiang.ebike.module.auth.dto.UserVO;
import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.entity.SysUser;
import com.jinjiang.ebike.module.auth.mapper.SysRoleMapper;
import com.jinjiang.ebike.module.auth.mapper.SysUserMapper;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;
import com.jinjiang.ebike.security.JwtService;
import com.jinjiang.ebike.security.LoginUser;

/**
 * Login, self-registration and current-user response assembly.
 */
@Service
public class AuthService {

	private static final String DEFAULT_REGISTER_ROLE = "USER";

	private final SysUserMapper userMapper;

	private final SysRoleMapper roleMapper;

	private final UserAuthService userAuthService;

	private final PasswordEncoder passwordEncoder;

	private final JwtService jwtService;

	private final LoginAttemptService loginAttemptService;

	private final OperationLogService operationLogService;

	public AuthService(SysUserMapper userMapper, SysRoleMapper roleMapper, UserAuthService userAuthService,
			PasswordEncoder passwordEncoder, JwtService jwtService, LoginAttemptService loginAttemptService,
			OperationLogService operationLogService) {
		this.userMapper = userMapper;
		this.roleMapper = roleMapper;
		this.userAuthService = userAuthService;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
		this.loginAttemptService = loginAttemptService;
		this.operationLogService = operationLogService;
	}

	@Transactional
	public LoginResponse login(LoginRequest request, String clientIp) {
		String username = request.username() == null ? "" : request.username().trim();
		String rawPassword = request.password() == null ? "" : request.password();
		if (username.isBlank() || rawPassword.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "用户名和密码不能为空");
		}
		String attemptKey = attemptKey(username, clientIp);
		if (this.loginAttemptService.isLocked(attemptKey)) {
			throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "登录失败次数过多，请稍后再试");
		}
		SysUser user = this.userAuthService.findByUsername(username);
		if (user == null || !this.passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
			this.loginAttemptService.recordFailure(attemptKey);
			throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
		}
		if (!Integer.valueOf(1).equals(user.getStatus())) {
			this.loginAttemptService.recordFailure(attemptKey);
			throw new BusinessException(ErrorCode.FORBIDDEN, "账号已停用");
		}
		this.loginAttemptService.recordSuccess(attemptKey);
		LoginUser loginUser = this.userAuthService.loadLoginUser(user.getId());
		if (loginUser == null) {
			throw new BusinessException(ErrorCode.FORBIDDEN, "账号已停用");
		}
		LocalDateTime loginAt = LocalDateTime.now();
		SysUser update = new SysUser();
		update.setId(user.getId());
		update.setLastLoginAt(loginAt);
		this.userMapper.updateById(update);
		LoginUser current = new LoginUser(loginUser.id(), loginUser.username(), loginUser.displayName(),
				loginUser.status(), loginUser.roles(), loginUser.permissions(), loginAt);
		JwtService.IssuedToken issued = this.jwtService.issue(current);
		UserVO userVO = toUserVO(current);
		return new LoginResponse(issued.token(), issued.expiresAt(), userVO, current.roleCodes(),
				current.permissions());
	}

	@Transactional
	public UserVO register(RegisterRequest request) {
		String username = request.username() == null ? "" : request.username().trim();
		String password = request.password() == null ? "" : request.password();
		String confirmPassword = request.confirmPassword() == null ? "" : request.confirmPassword();
		if (username.isBlank() || password.isBlank()) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "用户名和密码不能为空");
		}
		if (!password.equals(confirmPassword)) {
			throw new BusinessException(ErrorCode.VALIDATION_ERROR, "两次输入的密码不一致");
		}
		if (this.userMapper.selectByUsername(username) != null) {
			throw new BusinessException(ErrorCode.CONFLICT, "用户名已存在");
		}
		String displayName = request.displayName() == null ? "" : request.displayName().trim();
		if (displayName.isBlank()) {
			displayName = username;
		}
		SysRole role = this.roleMapper.selectByCode(DEFAULT_REGISTER_ROLE);
		if (role == null) {
			role = new SysRole();
			role.setCode(DEFAULT_REGISTER_ROLE);
			role.setName("师生用户");
			role.setDescription("师生用户默认角色");
			role.setStatus(1);
			this.roleMapper.insert(role);
		}
		SysUser user = new SysUser();
		user.setUsername(username);
		user.setPasswordHash(this.passwordEncoder.encode(password));
		user.setDisplayName(displayName);
		user.setStatus(1);
		this.userMapper.insert(user);
		this.userMapper.insertUserRole(user.getId(), role.getId());
		this.operationLogService.record("USER", user.getId(), "REGISTER", null, "1", user.getId(),
				"师生自行注册：" + username);
		List<RoleVO> roles = List.of(new RoleVO(role.getId(), role.getCode(), role.getName()));
		return new UserVO(user.getId(), user.getUsername(), user.getDisplayName(), user.getStatus(), roles, null);
	}

	public CurrentUserResponse toCurrentUser(LoginUser loginUser) {
		return new CurrentUserResponse(toUserVO(loginUser), loginUser.roleCodes(), loginUser.permissions());
	}

	private String attemptKey(String username, String clientIp) {
		String ip = clientIp == null ? "" : clientIp;
		return username.toLowerCase() + "|" + ip;
	}

	private UserVO toUserVO(LoginUser loginUser) {
		List<RoleVO> roles = loginUser.roles()
			.stream()
			.map(role -> new RoleVO(role.id(), role.code(), role.name()))
			.toList();
		return new UserVO(loginUser.id(), loginUser.username(), loginUser.displayName(), loginUser.status(), roles,
				loginUser.lastLoginAt());
	}

}
