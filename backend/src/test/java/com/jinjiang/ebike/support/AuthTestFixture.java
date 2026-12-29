package com.jinjiang.ebike.support;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Seeds a small RBAC graph into the MySQL test database for authentication tests.
 */
public final class AuthTestFixture {

	public static final String PASSWORD = "Test@123456";

	public static final String ADMIN_USERNAME = "admin";

	public static final String READER_USERNAME = "reader";

	public static final String NOBODY_USERNAME = "nobody";

	public static final String DISABLED_USERNAME = "disabled";

	private final JdbcTemplate jdbcTemplate;

	private final PasswordEncoder passwordEncoder;

	public AuthTestFixture(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
		this.jdbcTemplate = jdbcTemplate;
		this.passwordEncoder = passwordEncoder;
	}

	public void resetAndSeed() {
		this.jdbcTemplate.update("DELETE FROM sys_role_permission");
		this.jdbcTemplate.update("DELETE FROM sys_user_role");
		this.jdbcTemplate.update("DELETE FROM sys_permission");
		this.jdbcTemplate.update("DELETE FROM sys_role");
		this.jdbcTemplate.update("DELETE FROM sys_user");

		this.jdbcTemplate.update("INSERT INTO sys_role (id, code, name, description, status) VALUES (?, ?, ?, ?, ?)",
				1L, "ADMIN", "系统管理员", "测试管理员角色", 1);
		this.jdbcTemplate.update("INSERT INTO sys_role (id, code, name, description, status) VALUES (?, ?, ?, ?, ?)",
				2L, "READER", "只读测试角色", "拥有 test:read 权限", 1);
		this.jdbcTemplate.update("INSERT INTO sys_role (id, code, name, description, status) VALUES (?, ?, ?, ?, ?)",
				3L, "NOBODY", "无权限测试角色", null, 1);
		this.jdbcTemplate.update(
				"INSERT INTO sys_permission (id, code, name, permission_type, sort_order, status) VALUES (?, ?, ?, ?, ?, ?)",
				1L, "test:read", "测试读取权限", "API", 0, 1);
		this.jdbcTemplate.update("INSERT INTO sys_role_permission (role_id, permission_id) VALUES (?, ?)", 2L, 1L);

		String passwordHash = this.passwordEncoder.encode(PASSWORD);
		insertUser(101L, ADMIN_USERNAME, passwordHash, "管理员", 1);
		insertUser(102L, READER_USERNAME, passwordHash, "读者", 1);
		insertUser(103L, NOBODY_USERNAME, passwordHash, "无权限用户", 1);
		insertUser(104L, DISABLED_USERNAME, passwordHash, "停用用户", 0);

		this.jdbcTemplate.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)", 101L, 1L);
		this.jdbcTemplate.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)", 102L, 2L);
		this.jdbcTemplate.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)", 103L, 3L);
		this.jdbcTemplate.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)", 104L, 2L);
	}

	private void insertUser(long id, String username, String passwordHash, String displayName, int status) {
		this.jdbcTemplate.update("""
				INSERT INTO sys_user (id, username, password_hash, display_name, status)
				VALUES (?, ?, ?, ?, ?)
				""", id, username, passwordHash, displayName, status);
	}

}
