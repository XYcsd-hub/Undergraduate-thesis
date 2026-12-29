package com.jinjiang.ebike.database;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.mapper.SysRoleMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
class DatabaseInfrastructureTest {

	private static final List<String> EXPECTED_TABLES = List.of("sys_user", "sys_role", "sys_user_role",
			"sys_permission", "sys_role_permission");

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private SysRoleMapper roleMapper;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@BeforeEach
	@AfterEach
	void cleanTransactionRows() {
		this.jdbcTemplate.update("DELETE FROM sys_role WHERE code IN ('TX_ROLLBACK_TEST', 'TX_COMMIT_TEST')");
	}

	@Test
	void schemaAndConnectionPoolAreInitialized() {
		Integer one = this.jdbcTemplate.queryForObject("SELECT 1", Integer.class);
		assertEquals(1, one);
		String database = this.jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
		assertEquals("campus_ebike_test", database);
		List<String> tables = this.jdbcTemplate.queryForList("""
				SELECT table_name
				FROM information_schema.tables
				WHERE table_schema = DATABASE()
				  AND table_name IN ('sys_user', 'sys_role', 'sys_user_role', 'sys_permission', 'sys_role_permission')
				""", String.class);
		assertEquals(EXPECTED_TABLES.size(), tables.size());
		for (String table : EXPECTED_TABLES) {
			assertEquals(true, tables.contains(table), "missing table " + table);
		}
	}

	@Test
	void transactionRollsBackAndCommitsWithMyBatisPlusMapper() {
		TransactionTemplate transactionTemplate = new TransactionTemplate(this.transactionManager);
		assertThrows(IllegalStateException.class, () -> transactionTemplate.executeWithoutResult(status -> {
			this.roleMapper.insert(role("TX_ROLLBACK_TEST", "事务回滚测试"));
			throw new IllegalStateException("force rollback");
		}));
		assertNull(this.roleMapper.selectByCode("TX_ROLLBACK_TEST"));

		transactionTemplate.executeWithoutResult(status -> this.roleMapper.insert(role("TX_COMMIT_TEST", "事务提交测试")));
		SysRole saved = this.roleMapper.selectByCode("TX_COMMIT_TEST");
		assertNotNull(saved);
		assertEquals("事务提交测试", saved.getName());
	}

	private SysRole role(String code, String name) {
		SysRole role = new SysRole();
		role.setCode(code);
		role.setName(name);
		role.setDescription("基础设施事务测试角色");
		role.setStatus(1);
		return role;
	}

}
