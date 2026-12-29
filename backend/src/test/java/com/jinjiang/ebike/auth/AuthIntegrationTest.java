package com.jinjiang.ebike.auth;

import java.util.List;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jinjiang.ebike.security.JwtService;
import com.jinjiang.ebike.security.LoginUser;
import com.jinjiang.ebike.support.AuthTestFixture;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JwtService jwtService;

	@BeforeEach
	void setUp() {
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
	}

	@Test
	void healthEndpointIsPublicAndReturnsRequestId() throws Exception {
		this.mockMvc.perform(get("/api/v1/health").header("X-Request-Id", "test-request-1"))
			.andExpect(status().isOk())
			.andExpect(header().string("X-Request-Id", "test-request-1"))
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.requestId").value("test-request-1"))
			.andExpect(jsonPath("$.data.status").value("UP"));
	}

	@Test
	void loginReturnsTokenUserRolesAndPermissions() throws Exception {
		this.mockMvc.perform(loginRequest(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.requestId").isNotEmpty())
			.andExpect(jsonPath("$.data.token").isNotEmpty())
			.andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
			.andExpect(jsonPath("$.data.user.username").value(AuthTestFixture.READER_USERNAME))
			.andExpect(jsonPath("$.data.user.roles[0].code").value("READER"))
			.andExpect(jsonPath("$.data.roles[0]").value("READER"))
			.andExpect(jsonPath("$.data.permissions[0]").value("test:read"));
	}

	@Test
	void authenticatedUserCanReadMeAndLogout() throws Exception {
		String token = loginAndGetToken(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);
		this.mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.data.user.username").value(AuthTestFixture.READER_USERNAME))
			.andExpect(jsonPath("$.data.permissions[0]").value("test:read"));
		this.mockMvc.perform(post("/api/v1/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0));
	}

	@Test
	void loginRejectsWrongPasswordDisabledAccountAndBlankUsername() throws Exception {
		this.mockMvc.perform(loginRequest(AuthTestFixture.READER_USERNAME, "wrong-password"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40101))
			.andExpect(jsonPath("$.requestId").isNotEmpty());

		this.mockMvc.perform(loginRequest(AuthTestFixture.DISABLED_USERNAME, AuthTestFixture.PASSWORD))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));

		this.mockMvc
			.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"\",\"password\":\"x\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001))
			.andExpect(jsonPath("$.details.username").isNotEmpty());
	}

	@Test
	void protectedEndpointRequiresAuthenticationAndPermission() throws Exception {
		this.mockMvc.perform(get("/api/v1/test/protected"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40101));

		this.mockMvc
			.perform(get("/api/v1/test/protected").header(HttpHeaders.AUTHORIZATION,
					bearer(loginAndGetToken(AuthTestFixture.NOBODY_USERNAME, AuthTestFixture.PASSWORD))))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));

		this.mockMvc
			.perform(get("/api/v1/test/protected").header(HttpHeaders.AUTHORIZATION,
					bearer(loginAndGetToken(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.data.username").value(AuthTestFixture.READER_USERNAME));
	}

	@Test
	void adminRolePassesPermissionCheckAndInvalidOrDisabledTokenIsRejected() throws Exception {
		this.mockMvc
			.perform(get("/api/v1/test/protected").header(HttpHeaders.AUTHORIZATION,
					bearer(loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.username").value(AuthTestFixture.ADMIN_USERNAME));

		this.mockMvc.perform(get("/api/v1/test/protected").header(HttpHeaders.AUTHORIZATION, bearer("not-a-jwt")))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40101));

		LoginUser disabledUser = new LoginUser(104L, AuthTestFixture.DISABLED_USERNAME, "停用用户", 0,
				List.of(new LoginUser.RoleInfo(2L, "READER", "只读测试角色")), List.of("test:read"), null);
		String disabledToken = this.jwtService.issue(disabledUser).token();
		this.mockMvc.perform(get("/api/v1/test/protected").header(HttpHeaders.AUTHORIZATION, bearer(disabledToken)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value(40101));
	}

	private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder loginRequest(String username,
			String password) {
		String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
		return post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private String loginAndGetToken(String username, String password) throws Exception {
		MvcResult result = this.mockMvc.perform(loginRequest(username, password))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.token");
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

}
