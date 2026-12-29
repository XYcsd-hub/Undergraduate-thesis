package com.jinjiang.ebike.auth;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.security.crypto.password.PasswordEncoder;

import com.jinjiang.ebike.config.BootstrapAdminProperties;
import com.jinjiang.ebike.module.auth.bootstrap.AdminBootstrapRunner;
import com.jinjiang.ebike.module.auth.entity.SysRole;
import com.jinjiang.ebike.module.auth.entity.SysUser;
import com.jinjiang.ebike.module.auth.mapper.SysRoleMapper;
import com.jinjiang.ebike.module.auth.mapper.SysUserMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AdminBootstrapRunnerTest {

	@Test
	void skipsWhenBootstrapCredentialsAreBlank() {
		SysUserMapper userMapper = mock(SysUserMapper.class);
		SysRoleMapper roleMapper = mock(SysRoleMapper.class);
		PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
		AdminBootstrapRunner runner = new AdminBootstrapRunner(new BootstrapAdminProperties(" ", " ", "管理员"),
				userMapper, roleMapper, passwordEncoder);

		runner.run(null);

		verifyNoInteractions(userMapper, roleMapper, passwordEncoder);
	}

	@Test
	void createsAdminRoleAndUserWhenConfigured() {
		SysUserMapper userMapper = mock(SysUserMapper.class);
		SysRoleMapper roleMapper = mock(SysRoleMapper.class);
		PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
		when(userMapper.selectByUsername("root-admin")).thenReturn(null);
		when(roleMapper.selectByCode("ADMIN")).thenReturn(null);
		when(passwordEncoder.encode("Secret#123")).thenReturn("encoded-password");
		doAnswer(invocation -> {
			SysRole role = invocation.getArgument(0);
			role.setId(11L);
			return 1;
		}).when(roleMapper).insert(any(SysRole.class));
		doAnswer(invocation -> {
			SysUser user = invocation.getArgument(0);
			user.setId(100L);
			return 1;
		}).when(userMapper).insert(any(SysUser.class));
		AdminBootstrapRunner runner = new AdminBootstrapRunner(
				new BootstrapAdminProperties("root-admin", "Secret#123", "引导管理员"), userMapper, roleMapper,
				passwordEncoder);

		runner.run(null);

		ArgumentCaptor<SysUser> userCaptor = ArgumentCaptor.forClass(SysUser.class);
		verify(userMapper).insert(userCaptor.capture());
		SysUser saved = userCaptor.getValue();
		assertNotNull(saved);
		assertEquals("root-admin", saved.getUsername());
		assertEquals("encoded-password", saved.getPasswordHash());
		assertEquals("引导管理员", saved.getDisplayName());
		assertEquals(1, saved.getStatus());
		verify(roleMapper).insert(any(SysRole.class));
		verify(userMapper).insertUserRole(100L, 11L);
	}

}
