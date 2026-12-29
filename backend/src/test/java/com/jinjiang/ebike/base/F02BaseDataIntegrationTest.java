package com.jinjiang.ebike.base;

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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class F02BaseDataIntegrationTest {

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
		this.jdbcTemplate.update("DELETE FROM biz_vehicle");
		this.jdbcTemplate.update("DELETE FROM biz_battery");
		this.jdbcTemplate.update("DELETE FROM biz_area");
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
	}

	@Test
	void adminManagesAreasAndMapReturnsActiveBoundaries() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		String readerToken = loginAndGetToken(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);

		MvcResult areaResult = this.mockMvc
			.perform(jsonPost("/api/v1/areas", areaBody("中心站", "STATION", 20)).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.data.areaType").value("STATION"))
			.andExpect(jsonPath("$.data.boundary.length()").value(3))
			.andExpect(jsonPath("$.data.status").value(1))
			.andReturn();
		Integer areaId = JsonPath.read(areaResult.getResponse().getContentAsString(), "$.data.id");

		this.mockMvc
			.perform(get("/api/v1/areas?page=1&size=20&keyword=中心站&status=1").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1))
			.andExpect(jsonPath("$.data.list[0].name").value("中心站"));

		this.mockMvc.perform(get("/api/v1/areas/map").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.areas.length()").value(1));

		this.mockMvc.perform(get("/api/v1/areas").header(HttpHeaders.AUTHORIZATION, bearer(readerToken)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));

		Map<String, Object> invalidBoundary = areaBody("非法区域", "PARKING", null);
		invalidBoundary.put("boundary",
				List.of(Map.of("lng", 104.08, "lat", 30.55), Map.of("lng", 104.09, "lat", 30.55)));
		this.mockMvc
			.perform(jsonPost("/api/v1/areas", invalidBoundary).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001))
			.andExpect(jsonPath("$.message").value(containsString("边界至少需要 3 个顶点")))
			.andExpect(jsonPath("$.details.boundary").value("边界至少需要 3 个顶点"));

		this.mockMvc
			.perform(jsonPut("/api/v1/areas/" + areaId + "/status", Map.of("status", 0))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value(0));
		this.mockMvc.perform(get("/api/v1/areas/map").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.areas.length()").value(0));
	}

	@Test
	void adminManagesBatteriesVehiclesAndPreventsDuplicateBindings() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "车辆站", "STATION");
		Integer battery1 = createBattery(adminToken, "BAT-001");
		Integer battery2 = createBattery(adminToken, "BAT-002");

		this.mockMvc
			.perform(jsonPost("/api/v1/batteries", Map.of("batteryNo", "BAT-001")).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));
		this.mockMvc
			.perform(get("/api/v1/batteries?page=1&size=20&keyword=BAT").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(2));

		Integer vehicle1 = createVehicle(adminToken, "EB-001", battery1, areaId);
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", vehicleBody("EB-001", battery1, areaId))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", vehicleBody("EB-002", battery2, areaId))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("AVAILABLE"));

		this.mockMvc
			.perform(jsonPut("/api/v1/vehicles/" + vehicle1, Map.of("currentBatteryId", battery2))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));

		this.mockMvc
			.perform(get("/api/v1/vehicles?page=1&size=20&keyword=EB-&areaId=" + areaId + "&status=AVAILABLE")
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(2))
			.andExpect(jsonPath("$.data.list[0].status").value("AVAILABLE"));
	}

	@Test
	void vehicleStatusUpdateComputesGeofenceAndLiveQueryFilters() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "状态站", "STATION");
		MvcResult vehicleResult = this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", mapOf("vehicleNo", "EB-STATUS", "currentAreaId", areaId))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andReturn();
		Integer vehicleId = JsonPath.read(vehicleResult.getResponse().getContentAsString(), "$.data.id");

		Map<String, Object> inside = statusBody(104.085, 30.555, 88, "2026-12-25T20:10:00", "MANUAL");
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles/" + vehicleId + "/status", inside).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code").value(0))
			.andExpect(jsonPath("$.data.batteryLevel").value(88))
			.andExpect(jsonPath("$.data.currentAreaId").value(areaId))
			.andExpect(jsonPath("$.data.dataSource").value("MANUAL"));

		this.mockMvc
			.perform(get("/api/v1/vehicles/live?areaId=" + areaId + "&batteryMin=80&batteryMax=100")
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.length()").value(1))
			.andExpect(jsonPath("$.data[0].vehicleNo").value("EB-STATUS"))
			.andExpect(jsonPath("$.data[0].locationUpdatedAt").value("2026-12-25T20:10:00"));
		this.mockMvc
			.perform(get("/api/v1/vehicles/live?batteryMin=90").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.length()").value(0));

		Map<String, Object> outside = statusBody(104.2, 30.6, 70, "2026-12-25T20:11:00", "SIMULATED");
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles/" + vehicleId + "/status", outside).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.currentAreaId").doesNotExist());
		Long currentAreaId = this.jdbcTemplate.queryForObject("SELECT current_area_id FROM biz_vehicle WHERE id = ?",
				Long.class, vehicleId);
		org.junit.jupiter.api.Assertions.assertNull(currentAreaId);

		Map<String, Object> invalid = statusBody(104.085, 30.555, 101, "2026-12-25T20:12:00", "MANUAL");
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles/" + vehicleId + "/status", invalid).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
		Map<String, Object> invalidSource = statusBody(104.085, 30.555, 80, "2026-12-25T20:12:00", "UNKNOWN");
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles/" + vehicleId + "/status", invalidSource)
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void invalidReferencesAndForbiddenAccessAreRejected() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		String readerToken = loginAndGetToken(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);

		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", mapOf("vehicleNo", "EB-BAD", "currentBatteryId", 99999))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
		this.mockMvc
			.perform(jsonPost("/api/v1/areas", areaBody("非法类型", "UNKNOWN", null)).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
		this.mockMvc
			.perform(jsonPut("/api/v1/vehicles/999999", Map.of("currentAreaId", 1)).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value(40401));
		this.mockMvc.perform(get("/api/v1/vehicles").header(HttpHeaders.AUTHORIZATION, bearer(readerToken)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));
	}

	private Integer createArea(String token, String name, String areaType) throws Exception {
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/areas", areaBody(name, areaType, 10)).header(HttpHeaders.AUTHORIZATION,
					bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Integer createBattery(String token, String batteryNo) throws Exception {
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/batteries", Map.of("batteryNo", batteryNo, "status", "IDLE"))
				.header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Integer createVehicle(String token, String vehicleNo, Integer batteryId, Integer areaId) throws Exception {
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", vehicleBody(vehicleNo, batteryId, areaId))
				.header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.currentBatteryId").value(batteryId))
			.andExpect(jsonPath("$.data.currentAreaId").value(areaId))
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Map<String, Object> areaBody(String name, String areaType, Integer capacity) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("name", name);
		body.put("areaType", areaType);
		body.put("boundary", List.of(Map.of("lng", 104.08, "lat", 30.55), Map.of("lng", 104.09, "lat", 30.55),
				Map.of("lng", 104.085, "lat", 30.56)));
		if (capacity != null) {
			body.put("capacity", capacity);
		}
		return body;
	}

	private Map<String, Object> vehicleBody(String vehicleNo, Integer batteryId, Integer areaId) {
		return mapOf("vehicleNo", vehicleNo, "currentBatteryId", batteryId, "currentAreaId", areaId);
	}

	private Map<String, Object> statusBody(double longitude, double latitude, int batteryLevel, String reportedAt,
			String dataSource) {
		return mapOf("longitude", longitude, "latitude", latitude, "batteryLevel", batteryLevel, "faultFlag", 0,
				"reportedAt", reportedAt, "dataSource", dataSource);
	}

	private Map<String, Object> mapOf(Object... pairs) {
		Map<String, Object> map = new LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			map.put((String) pairs[i], pairs[i + 1]);
		}
		return map;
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
