package com.jinjiang.ebike.rules;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Stage9RulesIntegrationTest {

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
		for (String table : new String[] { "biz_dispatch_task", "biz_dispatch_plan_item", "biz_dispatch_plan",
				"biz_operation_log", "biz_alert", "biz_battery_swap", "biz_work_order", "biz_inspection",
				"biz_fault_report", "biz_rental", "biz_reservation", "biz_vehicle", "biz_battery", "biz_area",
				"sys_file" }) {
			this.jdbcTemplate.update("DELETE FROM " + table);
		}
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
	}

	@Test
	void registerCreatesDefaultUserRoleAndValidatesInput() throws Exception {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("username", "stu01");
		body.put("displayName", "学生一");
		body.put("password", "Secret#123");
		body.put("confirmPassword", "Secret#123");
		this.mockMvc.perform(jsonPost("/api/v1/auth/register", body))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.username").value("stu01"))
			.andExpect(jsonPath("$.data.status").value(1))
			.andExpect(jsonPath("$.data.roles[0].code").value("USER"));
		this.mockMvc.perform(jsonPost("/api/v1/auth/register", body))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));
		body.put("username", "stu02");
		body.put("confirmPassword", "Other#123");
		this.mockMvc.perform(jsonPost("/api/v1/auth/register", body))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
		this.mockMvc.perform(jsonPost("/api/v1/auth/login", Map.of("username", "stu01", "password", "Secret#123")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.roles[0]").value("USER"));
	}

	@Test
	void liveVehicleStaleFlagFollowsLocationFreshness() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "时效站", "STATION", 104.0, 30.0);
		Integer vehicleId = createVehicle(adminToken, "EB-STALE-1", areaId, null);
		String now = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
		Map<String, Object> statusBody = statusBody(104.0005, 30.0005, 80, now, "MANUAL");
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles/" + vehicleId + "/status", statusBody).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.stale").value(false));
		statusBody.put("reportedAt", LocalDateTime.now().minusMinutes(1).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles/" + vehicleId + "/status", statusBody).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.stale").value(true));
		MvcResult live = this.mockMvc
			.perform(get("/api/v1/vehicles/live").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andReturn();
		List<Boolean> stale = JsonPath.read(live.getResponse().getContentAsString(),
				"$.data[?(@.id == " + vehicleId + ")].stale");
		assertEquals(Boolean.TRUE, stale.get(0));
	}

	@Test
	void geofenceOverlapIsRejectedOnCreateUpdateAndEnable() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaA = createArea(adminToken, "重叠站A", "STATION", 104.0, 30.0);
		MvcResult overlap = this.mockMvc
			.perform(jsonPost("/api/v1/areas", areaBody("重叠站B", "STATION", 104.001, 30.001, null, 1))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901))
			.andReturn();
		assertTrue(overlap.getResponse().getContentAsString().contains("重叠"));
		Integer disjoint = createArea(adminToken, "独立站C", "STATION", 104.01, 30.0);
		this.mockMvc
			.perform(jsonPut("/api/v1/areas/" + areaA, areaBody("重叠站A", "STATION", 104.01, 30.0, 1, null))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict());
		MvcResult disabled = this.mockMvc
			.perform(jsonPost("/api/v1/areas", areaBody("停用重叠站D", "STATION", 104.0, 30.0, 0, 1))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andReturn();
		Integer disabledId = JsonPath.read(disabled.getResponse().getContentAsString(), "$.data.id");
		this.mockMvc
			.perform(jsonPut("/api/v1/areas/" + disabledId + "/status", Map.of("status", 1))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));
		assertEquals(3, this.jdbcTemplate.queryForObject("SELECT COUNT(*) FROM biz_area", Integer.class));
		assertTrue(disjoint > 0);
	}

	@Test
	void oneActiveReservationAndOneActiveRentalPerUser() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "限额站", "STATION", 104.0, 30.0);
		Integer vehicle1 = createVehicle(adminToken, "EB-LIMIT-1", areaId, null);
		Integer vehicle2 = createVehicle(adminToken, "EB-LIMIT-2", areaId, null);
		MvcResult first = this.mockMvc.perform(jsonPost("/api/v1/reservations", Map.of("vehicleId", vehicle1))
			.header(HttpHeaders.AUTHORIZATION, bearer(adminToken))).andExpect(status().isOk()).andReturn();
		Integer firstReservation = JsonPath.read(first.getResponse().getContentAsString(), "$.data.id");
		this.mockMvc
			.perform(jsonPost("/api/v1/reservations", Map.of("vehicleId", vehicle2)).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));
		this.mockMvc
			.perform(post("/api/v1/reservations/" + firstReservation + "/cancel").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk());
		MvcResult rental = this.mockMvc.perform(jsonPost("/api/v1/rentals", Map.of("vehicleId", vehicle1))
			.header(HttpHeaders.AUTHORIZATION, bearer(adminToken))).andExpect(status().isOk()).andReturn();
		Integer rentalId = JsonPath.read(rental.getResponse().getContentAsString(), "$.data.id");
		this.mockMvc
			.perform(jsonPost("/api/v1/rentals", Map.of("vehicleId", vehicle2)).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));
		this.mockMvc
			.perform(jsonPost("/api/v1/rentals/" + rentalId + "/finish",
					Map.of("longitude", 104.0005, "latitude", 30.0005))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.withinAllowedArea").value(true));
	}

	@Test
	void chargingStartAndEndUpdateVehicleStatusAndLevel() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "充电区", "CHARGING", 104.0, 30.0);
		Integer vehicleId = createVehicle(adminToken, "EB-CHARGE-1", areaId, null);
		this.mockMvc
			.perform(post("/api/v1/vehicles/" + vehicleId + "/charging/start").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("CHARGING"));
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles/" + vehicleId + "/charging/end", Map.of("batteryLevel", 92))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("AVAILABLE"))
			.andExpect(jsonPath("$.data.batteryLevel").value(92));
		this.mockMvc
			.perform(post("/api/v1/vehicles/" + vehicleId + "/charging/end").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40902));
		MvcResult rental = this.mockMvc.perform(jsonPost("/api/v1/rentals", Map.of("vehicleId", vehicleId))
			.header(HttpHeaders.AUTHORIZATION, bearer(adminToken))).andExpect(status().isOk()).andReturn();
		Integer rentalId = JsonPath.read(rental.getResponse().getContentAsString(), "$.data.id");
		Map<String, Object> unused = new LinkedHashMap<>();
		this.mockMvc
			.perform(post("/api/v1/vehicles/" + vehicleId + "/charging/start").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40902));
		this.mockMvc.perform(
				jsonPost("/api/v1/rentals/" + rentalId + "/finish", Map.of("longitude", 104.0005, "latitude", 30.0005))
					.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		assertTrue(unused.isEmpty());
	}

	@Test
	void faultReportReusesOpenOrderAndVerifyOutcomesAreEnforced() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "维修站", "STATION", 104.0, 30.0);
		Integer vehicleId = createVehicle(adminToken, "EB-WO-1", areaId, null);
		Map<String, Object> fault = new LinkedHashMap<>();
		fault.put("vehicleId", vehicleId);
		fault.put("faultType", "BRAKE");
		fault.put("description", "刹车异响");
		MvcResult firstReport = this.mockMvc
			.perform(jsonPost("/api/v1/fault-reports", fault).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("IN_WORK_ORDER"))
			.andReturn();
		Integer firstReportId = JsonPath.read(firstReport.getResponse().getContentAsString(), "$.data.id");
		assertEquals("FAULT", this.jdbcTemplate.queryForObject("SELECT status FROM biz_vehicle WHERE id = ?",
				String.class, vehicleId));
		fault.put("description", "再次上报：车灯不亮");
		this.mockMvc
			.perform(jsonPost("/api/v1/fault-reports", fault).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		assertEquals(1, this.jdbcTemplate.queryForObject("SELECT COUNT(*) FROM biz_work_order", Integer.class));
		Integer workOrderId = this.jdbcTemplate.queryForObject("SELECT id FROM biz_work_order LIMIT 1", Integer.class);
		this.mockMvc
			.perform(get("/api/v1/work-orders/" + workOrderId).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.logs[?(@.action == 'APPEND_REPORT')]").isNotEmpty());
		assertTrue(firstReportId > 0);

		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/assign", Map.of("assigneeId", 102))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions", Map.of("action", "START"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		assertEquals("MAINTENANCE", this.jdbcTemplate.queryForObject("SELECT status FROM biz_vehicle WHERE id = ?",
				String.class, vehicleId));
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions",
					Map.of("action", "COMPLETE", "repairResult", "已更换刹车片"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());

		grantPermissionToRole(2L, 900L, "workorder:handle");
		String readerToken = login(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions", Map.of("action", "VERIFY"))
				.header(HttpHeaders.AUTHORIZATION, bearer(readerToken)))
			.andExpect(status().isForbidden());

		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions",
					Map.of("action", "VERIFY", "verifyResult", "FAIL", "remark", "刹车仍有异响"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("REPAIRING"))
			.andExpect(jsonPath("$.data.verifyResult").value("FAIL"));
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions",
					Map.of("action", "COMPLETE", "repairResult", "重新维修"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions",
					Map.of("action", "VERIFY", "verifyResult", "SCRAP", "remark", "车架变形无法维修"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("COMPLETED"))
			.andExpect(jsonPath("$.data.verifyResult").value("SCRAP"));
		assertEquals("DISABLED", this.jdbcTemplate.queryForObject("SELECT status FROM biz_vehicle WHERE id = ?",
				String.class, vehicleId));

		Integer vehicle2 = createVehicle(adminToken, "EB-WO-2", areaId, null);
		fault.put("vehicleId", vehicle2);
		this.mockMvc
			.perform(jsonPost("/api/v1/fault-reports", fault).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		Integer order2 = this.jdbcTemplate.queryForObject(
				"SELECT id FROM biz_work_order WHERE vehicle_id = ? ORDER BY id DESC LIMIT 1", Integer.class, vehicle2);
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + order2 + "/assign", Map.of("assigneeId", 101))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + order2 + "/transitions", Map.of("action", "START"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + order2 + "/transitions",
					Map.of("action", "COMPLETE", "repairResult", "修复"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + order2 + "/transitions",
					Map.of("action", "VERIFY", "verifyResult", "PASS"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));
	}

	@Test
	void batteryLedgerAndSwapMaintainStatusAndLevels() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "换电站", "STATION", 104.0, 30.0);
		Integer oldBattery = createBattery(adminToken, "BAT-LEDGER-OLD", "IDLE", 80);
		Integer newBattery = createBattery(adminToken, "BAT-LEDGER-NEW", "IDLE", 95);
		Integer vehicleId = createVehicle(adminToken, "EB-LEDGER-1", areaId, oldBattery);
		Map<String, Object> swap = new LinkedHashMap<>();
		swap.put("vehicleId", vehicleId);
		swap.put("oldBatteryId", oldBattery);
		swap.put("newBatteryId", newBattery);
		swap.put("oldBatteryLevel", 40);
		swap.put("newBatteryLevel", 95);
		swap.put("areaId", areaId);
		this.mockMvc
			.perform(jsonPost("/api/v1/battery-swaps", swap).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		assertEquals("IDLE", this.jdbcTemplate.queryForObject("SELECT status FROM biz_battery WHERE id = ?",
				String.class, oldBattery));
		assertEquals(40, this.jdbcTemplate.queryForObject("SELECT battery_level FROM biz_battery WHERE id = ?",
				Integer.class, oldBattery));
		assertEquals("IN_USE", this.jdbcTemplate.queryForObject("SELECT status FROM biz_battery WHERE id = ?",
				String.class, newBattery));
		assertEquals(95, this.jdbcTemplate.queryForObject("SELECT battery_level FROM biz_battery WHERE id = ?",
				Integer.class, newBattery));
		this.mockMvc
			.perform(jsonPut("/api/v1/batteries/" + oldBattery,
					Map.of("batteryNo", "BAT-LEDGER-OLD", "status", "CHARGING", "batteryLevel", 88))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("CHARGING"))
			.andExpect(jsonPath("$.data.batteryLevel").value(88));
		this.mockMvc
			.perform(jsonPut("/api/v1/batteries/" + oldBattery,
					Map.of("batteryNo", "BAT-LEDGER-OLD", "status", "UNKNOWN"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void errorResponsesReturnCompleteActionableMessages() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		this.mockMvc
			.perform(get("/api/v1/rentals?page=abc&size=20").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001))
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("参数格式错误：page")))
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("整数")));
		this.mockMvc.perform(jsonPost("/api/v1/areas", Map.of()).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001))
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("参数校验失败：")))
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("区域名称不能为空")))
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("边界不能为空")))
			.andExpect(jsonPath("$.details.name").value("区域名称不能为空"))
			.andExpect(jsonPath("$.details.areaType").value("区域类型不能为空"))
			.andExpect(jsonPath("$.details.boundary").value("边界不能为空"));
		this.mockMvc
			.perform(post("/api/v1/reservations").contentType(MediaType.APPLICATION_JSON)
				.content("{bad-json")
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("请求体格式错误")));
		this.mockMvc.perform(get("/api/v1/not-exists-endpoint").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value("接口或请求的资源不存在"));
	}

	@Test
	void dashboardExposesSnapshotRatesAndDailyTrend() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "看板新站", "STATION", 104.0, 30.0);
		Integer vehicle1 = createVehicle(adminToken, "EB-DASH9-1", areaId, null);
		Integer vehicle2 = createVehicle(adminToken, "EB-DASH9-2", areaId, null);
		this.jdbcTemplate.update("UPDATE biz_vehicle SET battery_level = 80, fault_flag = 0 WHERE id IN (?, ?)",
				vehicle1, vehicle2);
		this.jdbcTemplate.update("UPDATE biz_vehicle SET status = 'IN_USE' WHERE id = ?", vehicle2);
		this.jdbcTemplate.update(
				"INSERT INTO biz_rental (user_id, vehicle_id, start_time, status, active_vehicle_id) VALUES (?, ?, NOW(), 'COMPLETED', NULL)",
				101L, vehicle1);
		this.jdbcTemplate.update(
				"""
						INSERT INTO biz_work_order (work_order_no, vehicle_id, source_type, description, status, creator_id, created_at)
						VALUES ('WO-DASH9-1', ?, 'MANUAL', '测试工单1', 'PENDING', 101, NOW()),
						       ('WO-DASH9-2', ?, 'MANUAL', '测试工单2', 'COMPLETED', 101, NOW())
						""",
				vehicle1, vehicle2);
		this.jdbcTemplate.update(
				"INSERT INTO biz_dispatch_task (task_no, plan_id, vehicle_id, from_area_id, to_area_id, status, created_at) "
						+ "VALUES ('DT9-1', 1, ?, ?, ?, 'COMPLETED', NOW()), ('DT9-2', 1, ?, ?, ?, 'PENDING', NOW())",
				vehicle1, areaId, areaId, vehicle2, areaId, areaId);
		String today = LocalDate.now().toString();
		this.mockMvc
			.perform(get("/api/v1/dashboard/overview?startDate=" + today + "&endDate=" + today)
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.totalVehicles").value(2))
			.andExpect(jsonPath("$.data.availableVehicles").value(1))
			.andExpect(jsonPath("$.data.inUseVehicles").value(1))
			.andExpect(jsonPath("$.data.faultVehicles").value(0))
			.andExpect(jsonPath("$.data.vehicleUsageRate").value(50.0))
			.andExpect(jsonPath("$.data.workOrderCompletionRate").value(50.0))
			.andExpect(jsonPath("$.data.dispatchCompletionRate").value(50.0))
			.andExpect(jsonPath("$.data.dispatchStats.taskCount").value(2))
			.andExpect(jsonPath("$.data.dispatchStats.taskCompletedCount").value(1))
			.andExpect(jsonPath("$.data.dailyTrend.length()").value(1))
			.andExpect(jsonPath("$.data.dailyTrend[0].rentalCount").value(1))
			.andExpect(jsonPath("$.data.dailyTrend[0].workOrderCount").value(2));
	}

	private void grantPermissionToRole(long roleId, long permissionId, String code) {
		this.jdbcTemplate.update(
				"INSERT INTO sys_permission (id, code, name, permission_type, sort_order, status) VALUES (?, ?, ?, 'API', 0, 1)",
				permissionId, code, code);
		this.jdbcTemplate.update("INSERT INTO sys_role_permission (role_id, permission_id) VALUES (?, ?)", roleId,
				permissionId);
	}

	private Integer createArea(String token, String name, String areaType, double lng, double lat) throws Exception {
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/areas", areaBody(name, areaType, lng, lat, 1, 1))
				.header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Map<String, Object> areaBody(String name, String areaType, double lng, double lat, Integer status,
			Integer unused) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("name", name);
		body.put("areaType", areaType);
		body.put("boundary", List.of(Map.of("lng", lng, "lat", lat), Map.of("lng", lng + 0.002, "lat", lat),
				Map.of("lng", lng + 0.002, "lat", lat + 0.002), Map.of("lng", lng, "lat", lat + 0.002)));
		if (status != null) {
			body.put("status", status);
		}
		return body;
	}

	private Integer createVehicle(String token, String vehicleNo, Integer areaId, Integer batteryId) throws Exception {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("vehicleNo", vehicleNo);
		body.put("currentAreaId", areaId);
		if (batteryId != null) {
			body.put("currentBatteryId", batteryId);
		}
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", body).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Integer createBattery(String token, String batteryNo, String status, Integer level) throws Exception {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("batteryNo", batteryNo);
		body.put("status", status);
		body.put("batteryLevel", level);
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/batteries", body).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Map<String, Object> statusBody(double lng, double lat, int batteryLevel, String reportedAt,
			String dataSource) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("longitude", lng);
		body.put("latitude", lat);
		body.put("batteryLevel", batteryLevel);
		body.put("faultFlag", 0);
		body.put("reportedAt", reportedAt);
		body.put("dataSource", dataSource);
		return body;
	}

	private String login(String username, String password) throws Exception {
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/auth/login", Map.of("username", username, "password", password)))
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
