package com.jinjiang.ebike.dispatch;

import java.time.LocalDate;
import java.util.ArrayList;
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

import com.jinjiang.ebike.module.dispatch.dto.DispatchGenerateRequest;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanGenerateVO;
import com.jinjiang.ebike.module.dispatch.dto.DispatchPlanVO;
import com.jinjiang.ebike.module.dispatch.dto.DispatchRuleOverrides;
import com.jinjiang.ebike.module.dispatch.service.DispatchService;
import com.jinjiang.ebike.module.maintenance.service.OperationLogService;
import com.jinjiang.ebike.support.AuthTestFixture;
import com.jinjiang.ebike.support.ConcurrentTestRunner;

import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class F09SafetyDashboardIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private DispatchService dispatchService;

	@Autowired
	private OperationLogService operationLogService;

	@BeforeEach
	void setUp() {
		this.jdbcTemplate.update("DELETE FROM biz_dispatch_plan_item");
		this.jdbcTemplate.update("DELETE FROM biz_dispatch_plan");
		this.jdbcTemplate.update("DELETE FROM biz_operation_log");
		this.jdbcTemplate.update("DELETE FROM biz_alert");
		this.jdbcTemplate.update("DELETE FROM biz_battery_swap");
		this.jdbcTemplate.update("DELETE FROM biz_work_order");
		this.jdbcTemplate.update("DELETE FROM biz_inspection");
		this.jdbcTemplate.update("DELETE FROM biz_fault_report");
		this.jdbcTemplate.update("DELETE FROM biz_rental");
		this.jdbcTemplate.update("DELETE FROM biz_reservation");
		this.jdbcTemplate.update("DELETE FROM biz_vehicle");
		this.jdbcTemplate.update("DELETE FROM biz_battery");
		this.jdbcTemplate.update("DELETE FROM biz_area");
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
	}

	@Test
	void dispatchPlanGenerationEditConfirmAndReject() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer sourceArea = createArea(adminToken, "调出站", "STATION");
		Integer destArea = createArea(adminToken, "调入站", "STATION");
		List<Integer> sourceVehicles = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			Integer vehicleId = createVehicle(adminToken, "EB-DISP-" + i, sourceArea);
			sourceVehicles.add(vehicleId);
			this.jdbcTemplate.update(
					"UPDATE biz_vehicle SET battery_level = 80, status = 'AVAILABLE', fault_flag = 0 WHERE id = ?",
					vehicleId);
		}

		this.mockMvc.perform(get("/api/v1/dispatch/inventory").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.length()").value(2))
			.andExpect(jsonPath("$.data[0].available").value(4))
			.andExpect(jsonPath("$.data[1].available").value(0));

		MvcResult generated = this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/plans/generate",
					Map.of("ruleOverrides",
							Map.of("shortageThreshold", 2, "surplusThreshold", 2, "minBatteryLevel", 30)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.plan.status").value("DRAFT"))
			.andExpect(jsonPath("$.data.plan.items.length()").value(2))
			.andReturn();
		Integer planId = JsonPath.read(generated.getResponse().getContentAsString(), "$.data.plan.id");
		Integer firstVehicleId = JsonPath.read(generated.getResponse().getContentAsString(),
				"$.data.plan.items[0].vehicleId");

		Map<String, Object> updateBody = Map.of("items", List
			.of(mapOf("fromAreaId", sourceArea, "toAreaId", destArea, "vehicleId", firstVehicleId, "reason", "人工调整")));
		this.mockMvc
			.perform(jsonPut("/api/v1/dispatch/plans/" + planId, updateBody).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.items.length()").value(1))
			.andExpect(jsonPath("$.data.items[0].reason").value("人工调整"));

		this.mockMvc
			.perform(post("/api/v1/dispatch/plans/" + planId + "/confirm").contentType(MediaType.APPLICATION_JSON)
				.content("{}")
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("CONFIRMED"));
		this.mockMvc
			.perform(post("/api/v1/dispatch/plans/" + planId + "/confirm").contentType(MediaType.APPLICATION_JSON)
				.content("{}")
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40902));

		MvcResult second = this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/plans/generate",
					Map.of("ruleOverrides",
							Map.of("shortageThreshold", 2, "surplusThreshold", 2, "minBatteryLevel", 30)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andReturn();
		Integer secondPlanId = JsonPath.read(second.getResponse().getContentAsString(), "$.data.plan.id");
		this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/plans/" + secondPlanId + "/reject", Map.of("reason", "暂不需要"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("REJECTED"));
		this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/plans/" + secondPlanId + "/reject", Map.of("reason", "再次驳回"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40902));
		this.mockMvc
			.perform(get("/api/v1/dispatch/plans?page=1&size=20&status=CONFIRMED").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1));
		assertEquals(4, sourceVehicles.size());
	}

	@Test
	void concurrentConfirmAllowsOnlyOneSuccess() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer sourceArea = createArea(adminToken, "并发调出站", "STATION");
		Integer destArea = createArea(adminToken, "并发调入站", "STATION");
		for (int i = 0; i < 4; i++) {
			Integer vehicleId = createVehicle(adminToken, "EB-CONC-DISP-" + i, sourceArea);
			this.jdbcTemplate.update(
					"UPDATE biz_vehicle SET battery_level = 80, status = 'AVAILABLE', fault_flag = 0 WHERE id = ?",
					vehicleId);
		}
		DispatchPlanGenerateVO generated = this.dispatchService.generate(101L, new DispatchGenerateRequest(
				List.of(sourceArea.longValue(), destArea.longValue()), new DispatchRuleOverrides(2, 2, 30)));
		assertNotNull(generated.plan());
		Long planId = generated.plan().id();

		int[] result = ConcurrentTestRunner.run(8, () -> {
			this.dispatchService.confirm(planId, "并发确认", 101L);
			return null;
		});

		assertEquals(1, result[0]);
		assertEquals(7, result[1]);
		DispatchPlanVO detail = this.dispatchService.detail(planId);
		assertEquals("CONFIRMED", detail.status());
		long confirmLogs = this.operationLogService.list("DISPATCH_PLAN", planId)
			.stream()
			.filter(log -> "CONFIRM".equals(log.getAction()))
			.count();
		assertEquals(1, confirmLogs);
	}

	@Test
	void manualChargingAlertCanBeListedAndHandled() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "充电站", "CHARGING");
		Integer vehicleId = createVehicle(adminToken, "EB-ALERT-1", areaId);

		Map<String, Object> alertBody = new LinkedHashMap<>();
		alertBody.put("alertType", "CHARGING_ANOMALY");
		alertBody.put("vehicleId", vehicleId);
		alertBody.put("areaId", areaId);
		alertBody.put("description", "充电区异味");
		MvcResult created = this.mockMvc
			.perform(jsonPost("/api/v1/alerts", alertBody).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.alertType").value("CHARGING_ANOMALY"))
			.andExpect(jsonPath("$.data.status").value("OPEN"))
			.andReturn();
		Integer alertId = JsonPath.read(created.getResponse().getContentAsString(), "$.data.id");

		this.mockMvc
			.perform(get("/api/v1/alerts?page=1&size=20&alertType=CHARGING_ANOMALY&status=OPEN")
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1));
		this.mockMvc
			.perform(post("/api/v1/alerts/" + alertId + "/handle").contentType(MediaType.APPLICATION_JSON)
				.content(this.objectMapper.writeValueAsString(Map.of("status", "HANDLED", "handleResult", "已断电并检查")))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("HANDLED"))
			.andExpect(jsonPath("$.data.handleResult").value("已断电并检查"));
		this.mockMvc
			.perform(post("/api/v1/alerts/" + alertId + "/handle").contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"DISMISSED\"}")
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40902));

		alertBody.put("alertType", "ILLEGAL_PARKING");
		this.mockMvc
			.perform(jsonPost("/api/v1/alerts", alertBody).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void dashboardOverviewUsesPeriodMetricsAndStationInventory() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "看板站", "STATION");
		Integer vehicle1 = createVehicle(adminToken, "EB-DASH-1", areaId);
		Integer vehicle2 = createVehicle(adminToken, "EB-DASH-2", areaId);
		this.jdbcTemplate.update(
				"UPDATE biz_vehicle SET battery_level = 80, status = 'AVAILABLE', fault_flag = 0 WHERE id IN (?, ?)",
				vehicle1, vehicle2);
		this.jdbcTemplate.update(
				"INSERT INTO biz_rental (user_id, vehicle_id, start_time, status, active_vehicle_id) VALUES (?, ?, NOW(), 'COMPLETED', NULL)",
				101L, vehicle1);
		this.jdbcTemplate.update(
				"""
						INSERT INTO biz_work_order (work_order_no, vehicle_id, source_type, description, status, creator_id, created_at)
						VALUES ('WO-DASH-1', ?, 'MANUAL', '测试工单1', 'PENDING', 101, NOW()),
						       ('WO-DASH-2', ?, 'MANUAL', '测试工单2', 'COMPLETED', 101, NOW())
						""",
				vehicle1, vehicle2);
		this.jdbcTemplate.update(
				"INSERT INTO biz_dispatch_plan (plan_no, status, generated_at) VALUES ('DP-DASH-1', 'DRAFT', NOW())");

		String today = LocalDate.now().toString();
		this.mockMvc
			.perform(get("/api/v1/dashboard/overview?startDate=" + today + "&endDate=" + today)
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.period.startDate").value(today))
			.andExpect(jsonPath("$.data.vehicleUsageRate").value(50.0))
			.andExpect(jsonPath("$.data.faultFrequency").value(2))
			.andExpect(jsonPath("$.data.workOrderStats.total").value(2))
			.andExpect(jsonPath("$.data.workOrderStats.pending").value(1))
			.andExpect(jsonPath("$.data.workOrderStats.completed").value(1))
			.andExpect(jsonPath("$.data.stationSupplyDemand.length()").value(1))
			.andExpect(jsonPath("$.data.stationSupplyDemand[0].available").value(2))
			.andExpect(jsonPath("$.data.dispatchStats.planCount").value(1));
	}

	private static final java.util.concurrent.atomic.AtomicInteger AREA_SEQ = new java.util.concurrent.atomic.AtomicInteger();

	private Integer createArea(String token, String name, String areaType) throws Exception {
		int index = AREA_SEQ.getAndIncrement();
		double baseLng = 104.0 + index * 0.004;
		double baseLat = 30.4;
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("name", name);
		body.put("areaType", areaType);
		body.put("boundary",
				List.of(Map.of("lng", baseLng, "lat", baseLat), Map.of("lng", baseLng + 0.002, "lat", baseLat),
						Map.of("lng", baseLng + 0.001, "lat", baseLat + 0.002)));
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/areas", body).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Integer createVehicle(String token, String vehicleNo, Integer areaId) throws Exception {
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", Map.of("vehicleNo", vehicleNo, "currentAreaId", areaId))
				.header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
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
