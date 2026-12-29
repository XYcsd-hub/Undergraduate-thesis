package com.jinjiang.ebike.auth;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jinjiang.ebike.support.AuthTestFixture;

import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class F12UserRoleIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private ObjectMapper objectMapper;

	@BeforeEach
	void setUp() {
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
	}

	@Test
	void adminCanListCreateAndManageUsersAndRoles() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		String readerToken = loginAndGetToken(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);

		this.mockMvc
			.perform(get("/api/v1/users?page=1&size=20&keyword=reader").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.data.total").value(1))
			.andExpect(jsonPath("$.data.list[0].username").value(AuthTestFixture.READER_USERNAME));

		this.mockMvc.perform(get("/api/v1/users").header(HttpHeaders.AUTHORIZATION, bearer(readerToken)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));

		Map<String, Object> createBody = new LinkedHashMap<>();
		createBody.put("username", "newuser");
		createBody.put("password", AuthTestFixture.PASSWORD);
		createBody.put("displayName", "新用户");
		createBody.put("roleIds", List.of(2));
		MvcResult createResult = this.mockMvc
			.perform(jsonPost("/api/v1/users", createBody).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.data.username").value("newuser"))
			.andExpect(jsonPath("$.data.status").value(1))
			.andExpect(jsonPath("$.data.roles[0].code").value("READER"))
			.andReturn();
		Integer newUserId = JsonPath.read(createResult.getResponse().getContentAsString(), "$.data.id");

		this.mockMvc
			.perform(jsonPost("/api/v1/users", createBody).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));

		Map<String, Object> invalidRoleBody = new LinkedHashMap<>(createBody);
		invalidRoleBody.put("username", "invalid-role-user");
		invalidRoleBody.put("roleIds", List.of(99999));
		this.mockMvc
			.perform(jsonPost("/api/v1/users", invalidRoleBody).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));

		this.mockMvc
			.perform(jsonPut("/api/v1/users/" + newUserId + "/roles", Map.of("roleIds", List.of(3)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.roles[0].code").value("NOBODY"));

		this.mockMvc
			.perform(get("/api/v1/users?page=1&size=20&roleCode=NOBODY").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(2));

		this.mockMvc
			.perform(jsonPut("/api/v1/users/" + newUserId + "/status", Map.of("status", 0))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value(0));

		this.mockMvc.perform(loginRequest("newuser", AuthTestFixture.PASSWORD))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));

		this.mockMvc
			.perform(jsonPut("/api/v1/users/" + newUserId + "/status", Map.of("status", 1))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value(1));

		this.mockMvc.perform(loginRequest("newuser", AuthTestFixture.PASSWORD))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.user.roles[0].code").value("NOBODY"));

		this.mockMvc.perform(get("/api/v1/users?page=2&size=2").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.page").value(2))
			.andExpect(jsonPath("$.data.size").value(2))
			.andExpect(jsonPath("$.data.total").value(5))
			.andExpect(jsonPath("$.data.list.length()").value(2));
	}

	@Test
	void rolePermissionChangesControlAccessAndAreReloadedOnNextRequest() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		String readerToken = loginAndGetToken(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);

		this.mockMvc.perform(get("/api/v1/permissions").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.data[0].code").value("test:read"));

		this.mockMvc.perform(get("/api/v1/roles").header(HttpHeaders.AUTHORIZATION, bearer(readerToken)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));

		MvcResult roleResult = this.mockMvc
			.perform(jsonPost("/api/v1/roles", Map.of("code", "CHECKER", "name", "检查员", "description", "测试角色"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.data.code").value("CHECKER"))
			.andReturn();
		Integer roleId = JsonPath.read(roleResult.getResponse().getContentAsString(), "$.data.id");

		this.mockMvc
			.perform(jsonPost("/api/v1/roles", Map.of("code", "CHECKER", "name", "重复角色"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));

		this.mockMvc
			.perform(jsonPut("/api/v1/roles/" + roleId + "/permissions", Map.of("permissionIds", List.of(1)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.permissionIds[0]").value(1));

		Map<String, Object> checkerBody = new LinkedHashMap<>();
		checkerBody.put("username", "checker");
		checkerBody.put("password", AuthTestFixture.PASSWORD);
		checkerBody.put("displayName", "检查员");
		checkerBody.put("roleIds", List.of(roleId));
		this.mockMvc
			.perform(jsonPost("/api/v1/users", checkerBody).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.roles[0].code").value("CHECKER"));
		String checkerToken = loginAndGetToken("checker", AuthTestFixture.PASSWORD);
		this.mockMvc.perform(get("/api/v1/test/protected").header(HttpHeaders.AUTHORIZATION, bearer(checkerToken)))
			.andExpect(status().isOk());

		this.mockMvc
			.perform(jsonPut("/api/v1/roles/" + roleId + "/permissions", Map.of("permissionIds", List.of()))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.permissionIds.length()").value(0));

		this.mockMvc.perform(get("/api/v1/test/protected").header(HttpHeaders.AUTHORIZATION, bearer(checkerToken)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));

		this.mockMvc.perform(loginRequest("checker", AuthTestFixture.PASSWORD))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.permissions.length()").value(0));

		this.mockMvc
			.perform(jsonPut("/api/v1/roles/" + roleId + "/permissions", Map.of("permissionIds", List.of(99999)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));

		this.mockMvc
			.perform(get("/api/v1/roles?page=1&size=20&keyword=CHECKER").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1))
			.andExpect(jsonPath("$.data.list[0].code").value("CHECKER"));
	}

	@Test
	void validationAndNotFoundErrorsAreMappedForAdminEndpoints() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Map<String, Object> blankDisplayName = new LinkedHashMap<>();
		blankDisplayName.put("username", "blank-name");
		blankDisplayName.put("password", AuthTestFixture.PASSWORD);
		blankDisplayName.put("displayName", "");
		blankDisplayName.put("roleIds", List.of(2));
		this.mockMvc
			.perform(jsonPost("/api/v1/users", blankDisplayName).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001))
			.andExpect(jsonPath("$.details.displayName").isNotEmpty());

		this.mockMvc
			.perform(jsonPut("/api/v1/users/999999/status", Map.of("status", 0)).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40401));

		this.mockMvc
			.perform(jsonPut("/api/v1/users/999999/roles", Map.of("roleIds", List.of(2)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40401));

		this.mockMvc
			.perform(jsonPut("/api/v1/roles/999999/permissions", Map.of("permissionIds", List.of(1)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40401));
	}

	private MockHttpServletRequestBuilder loginRequest(String username, String password) throws Exception {
		return jsonPost("/api/v1/auth/login", Map.of("username", username, "password", password));
	}

	private String loginAndGetToken(String username, String password) throws Exception {
		MvcResult result = this.mockMvc.perform(loginRequest(username, password))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.token");
	}

	private MockHttpServletRequestBuilder jsonPost(String path, Object body) throws Exception {
		return post(path).contentType(MediaType.APPLICATION_JSON).content(this.objectMapper.writeValueAsString(body));
	}

	private MockHttpServletRequestBuilder jsonPut(String path, Object body) throws Exception {
		return put(path).contentType(MediaType.APPLICATION_JSON).content(this.objectMapper.writeValueAsString(body));
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

}
