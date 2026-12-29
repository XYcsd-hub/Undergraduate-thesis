package com.jinjiang.ebike.module.auth.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.jinjiang.ebike.config.BootstrapAdminProperties;
import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.entity.SysUser;
import com.jinjiang.ebike.module.auth.mapper.SysRoleMapper;
import com.jinjiang.ebike.module.auth.mapper.SysUserMapper;

/**
 * Creates the first administrator only when bootstrap environment variables are provided.
 * No default password is hardcoded.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

	private static final String ADMIN_ROLE_CODE = "ADMIN";

	private final BootstrapAdminProperties properties;

	private final SysUserMapper userMapper;

	private final SysRoleMapper roleMapper;

	private final PasswordEncoder passwordEncoder;

	public AdminBootstrapRunner(BootstrapAdminProperties properties, SysUserMapper userMapper, SysRoleMapper roleMapper,
			PasswordEncoder passwordEncoder) {
		this.properties = properties;
		this.userMapper = userMapper;
		this.roleMapper = roleMapper;
		this.passwordEncoder = passwordEncoder;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		String username = this.properties.username().trim();
		String password = this.properties.password();
		if (username.isBlank() || password.isBlank()) {
			log.info("Admin bootstrap skipped: BOOTSTRAP_ADMIN_USERNAME/BOOTSTRAP_ADMIN_PASSWORD not configured");
			return;
		}
		if (this.userMapper.selectByUsername(username) != null) {
			log.info("Admin bootstrap skipped: user '{}' already exists", username);
			return;
		}
		SysRole adminRole = this.roleMapper.selectByCode(ADMIN_ROLE_CODE);
		if (adminRole == null) {
			adminRole = new SysRole();
			adminRole.setCode(ADMIN_ROLE_CODE);
			adminRole.setName("系统管理员");
			adminRole.setDescription("系统初始化管理员角色");
			adminRole.setStatus(1);
			this.roleMapper.insert(adminRole);
		}
		else if (!Integer.valueOf(1).equals(adminRole.getStatus())) {
			adminRole.setStatus(1);
			this.roleMapper.updateById(adminRole);
		}
		SysUser user = new SysUser();
		user.setUsername(username);
		user.setPasswordHash(this.passwordEncoder.encode(password));
		user.setDisplayName(this.properties.displayName());
		user.setStatus(1);
		this.userMapper.insert(user);
		this.userMapper.insertUserRole(user.getId(), adminRole.getId());
		log.info("Admin bootstrap created user '{}' with role '{}'", username, ADMIN_ROLE_CODE);
	}

}
