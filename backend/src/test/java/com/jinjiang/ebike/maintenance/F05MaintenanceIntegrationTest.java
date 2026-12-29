package com.jinjiang.ebike.maintenance;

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

import com.jinjiang.ebike.module.maintenance.dto.WorkOrderAssignRequest;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderTransitionRequest;
import com.jinjiang.ebike.module.maintenance.dto.WorkOrderVO;
import com.jinjiang.ebike.module.maintenance.service.WorkOrderService;
import com.jinjiang.ebike.module.safety.dto.AlertCreateRequest;
import com.jinjiang.ebike.module.safety.dto.AlertVO;
import com.jinjiang.ebike.module.safety.service.AlertService;
import com.jinjiang.ebike.support.AuthTestFixture;
import com.jinjiang.ebike.support.ConcurrentTestRunner;

import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class F05MaintenanceIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private WorkOrderService workOrderService;

	@Autowired
	private AlertService alertService;

	@BeforeEach
	void setUp() {
		this.jdbcTemplate.update("DELETE FROM biz_operation_log");
		this.jdbcTemplate.update("DELETE FROM biz_battery_swap");
		this.jdbcTemplate.update("DELETE FROM biz_work_order");
		this.jdbcTemplate.update("DELETE FROM biz_inspection");
		this.jdbcTemplate.update("DELETE FROM biz_fault_report");
		this.jdbcTemplate.update("DELETE FROM biz_alert");
		this.jdbcTemplate.update("DELETE FROM biz_rental");
		this.jdbcTemplate.update("DELETE FROM biz_reservation");
		this.jdbcTemplate.update("DELETE FROM biz_vehicle");
		this.jdbcTemplate.update("DELETE FROM biz_battery");
		this.jdbcTemplate.update("DELETE FROM biz_area");
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
	}

	@Test
	void faultReportCreatesWorkOrderAndFullRepairFlowIsTraced() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "维修站", "STATION");
		Integer batteryId = createBattery(adminToken, "BAT-MAINT-1");
		Integer vehicleId = createVehicle(adminToken, "EB-MAINT-1", batteryId, areaId);

		Map<String, Object> faultBody = new LinkedHashMap<>();
		faultBody.put("vehicleId", vehicleId);
		faultBody.put("faultType", "BRAKE");
		faultBody.put("description", "刹车异响");
		faultBody.put("longitude", 104.085);
		faultBody.put("latitude", 30.555);
		MvcResult faultResult = this.mockMvc
			.perform(jsonPost("/api/v1/fault-reports", faultBody).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("IN_WORK_ORDER"))
			.andReturn();
		Integer faultId = JsonPath.read(faultResult.getResponse().getContentAsString(), "$.data.id");
		assertEquals(1, this.jdbcTemplate.queryForObject("SELECT fault_flag FROM biz_vehicle WHERE id = ?",
				Integer.class, vehicleId));
		Integer workOrderId = this.jdbcTemplate.queryForObject(
				"SELECT id FROM biz_work_order WHERE source_type = 'FAULT_REPORT' AND source_id = ?", Integer.class,
				faultId);
		assertNotNull(workOrderId);

		Map<String, Object> inspectionBody = new LinkedHashMap<>();
		inspectionBody.put("vehicleId", vehicleId);
		inspectionBody.put("inspectionResult", "ABNORMAL");
		inspectionBody.put("issueDescription", "轮胎磨损");
		this.mockMvc
			.perform(jsonPost("/api/v1/inspections", inspectionBody).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.inspectionResult").value("ABNORMAL"));
		this.mockMvc
			.perform(get("/api/v1/inspections?page=1&size=20&result=ABNORMAL").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1));
		inspectionBody.put("inspectionResult", "UNKNOWN");
		this.mockMvc
			.perform(jsonPost("/api/v1/inspections", inspectionBody).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));

		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/assign", Map.of("assigneeId", 102))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("ASSIGNED"))
			.andExpect(jsonPath("$.data.assigneeId").value(102));
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions", Map.of("action", "START"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("REPAIRING"));
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions",
					Map.of("action", "COMPLETE", "repairResult", "已更换刹车片"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("PENDING_VERIFY"))
			.andExpect(jsonPath("$.data.repairResult").value("已更换刹车片"));
		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions", Map.of("action", "VERIFY"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("COMPLETED"));

		assertEquals(0, this.jdbcTemplate.queryForObject("SELECT fault_flag FROM biz_vehicle WHERE id = ?",
				Integer.class, vehicleId));
		this.mockMvc
			.perform(get("/api/v1/work-orders/" + workOrderId).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.logs.length()").value(5))
			.andExpect(jsonPath("$.data.logs[0].action").value("CREATE"))
			.andExpect(jsonPath("$.data.logs[4].action").value("VERIFY"));
		this.mockMvc
			.perform(get("/api/v1/fault-reports?page=1&size=20&status=CLOSED").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1));

		this.mockMvc
			.perform(jsonPost("/api/v1/work-orders/" + workOrderId + "/transitions", Map.of("action", "START"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40902));
	}

	@Test
	void batterySwapUpdatesVehicleAndRejectsInvalidOldBattery() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "换电站", "STATION");
		Integer oldBattery = createBattery(adminToken, "BAT-OLD-1");
		Integer newBattery = createBattery(adminToken, "BAT-NEW-1");
		Integer vehicleId = createVehicle(adminToken, "EB-SWAP-1", oldBattery, areaId);

		Map<String, Object> swapBody = new LinkedHashMap<>();
		swapBody.put("vehicleId", vehicleId);
		swapBody.put("oldBatteryId", oldBattery);
		swapBody.put("newBatteryId", newBattery);
		swapBody.put("newBatteryLevel", 95);
		swapBody.put("areaId", areaId);
		this.mockMvc
			.perform(jsonPost("/api/v1/battery-swaps", swapBody).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.newBatteryId").value(newBattery));
		assertEquals(newBattery.longValue(), this.jdbcTemplate
			.queryForObject("SELECT current_battery_id FROM biz_vehicle WHERE id = ?", Long.class, vehicleId));
		assertEquals(95, this.jdbcTemplate.queryForObject("SELECT battery_level FROM biz_vehicle WHERE id = ?",
				Integer.class, vehicleId));

		this.mockMvc
			.perform(get("/api/v1/battery-swaps?page=1&size=20&batteryNo=BAT-NEW-1").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1));

		swapBody.put("oldBatteryLevel", 50);
		swapBody.put("oldBatteryId", oldBattery);
		swapBody.put("newBatteryLevel", 80);
		Map<String, Object> invalidSwap = new LinkedHashMap<>(swapBody);
		invalidSwap.put("newBatteryId", oldBattery);
		this.mockMvc
			.perform(jsonPost("/api/v1/battery-swaps", invalidSwap).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void concurrentWorkOrderTransitionAndAlertHandlingHaveSingleWinner() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "并发处理站", "STATION");
		Integer batteryId = createBattery(adminToken, "BAT-CONC-1");
		Integer vehicleId = createVehicle(adminToken, "EB-CONC-1", batteryId, areaId);

		WorkOrderVO workOrder = this.workOrderService.createFromSource(vehicleId.longValue(), "MANUAL", null, "并发测试工单",
				101L);
		this.workOrderService.assign(workOrder.id(), new WorkOrderAssignRequest(101L), 101L);
		int[] workOrderResult = ConcurrentTestRunner.run(8, () -> {
			this.workOrderService.transition(workOrder.id(), new WorkOrderTransitionRequest("START", null, null, null),
					101L);
			return null;
		});
		assertEquals(1, workOrderResult[0]);
		assertEquals(7, workOrderResult[1]);
		assertEquals("REPAIRING", this.jdbcTemplate.queryForObject("SELECT status FROM biz_work_order WHERE id = ?",
				String.class, workOrder.id()));
		assertEquals(1, this.jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM biz_operation_log WHERE biz_type = 'WORK_ORDER' AND biz_id = ? AND action = 'START'",
				Integer.class, workOrder.id()));

		AlertVO alert = this.alertService.createManual(101L, new AlertCreateRequest("CHARGING_ANOMALY",
				vehicleId.longValue(), areaId.longValue(), null, null, "并发充电异常"));
		int[] alertResult = ConcurrentTestRunner.run(8, () -> {
			this.alertService.handle(alert.id(), "HANDLED", "并发处理完成", 101L);
			return null;
		});
		assertEquals(1, alertResult[0]);
		assertEquals(7, alertResult[1]);
		assertEquals("HANDLED", this.alertService.detail(alert.id()).status());
		assertEquals(1, this.jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM biz_operation_log WHERE biz_type = 'ALERT' AND biz_id = ? AND action = 'HANDLE'",
				Integer.class, alert.id()));
	}

	private Integer createArea(String token, String name, String areaType) throws Exception {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("name", name);
		body.put("areaType", areaType);
		body.put("boundary", List.of(Map.of("lng", 104.08, "lat", 30.55), Map.of("lng", 104.09, "lat", 30.55),
				Map.of("lng", 104.085, "lat", 30.56)));
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/areas", body).header(HttpHeaders.AUTHORIZATION, bearer(token)))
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
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("vehicleNo", vehicleNo);
		body.put("currentBatteryId", batteryId);
		body.put("currentAreaId", areaId);
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", body).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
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

	private String bearer(String token) {
		return "Bearer " + token;
	}

}
