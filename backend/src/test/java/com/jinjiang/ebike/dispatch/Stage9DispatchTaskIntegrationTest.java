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

import com.jinjiang.ebike.module.dispatch.service.DispatchTaskService;
import com.jinjiang.ebike.support.AuthTestFixture;
import com.jinjiang.ebike.support.ConcurrentTestRunner;

import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Stage9DispatchTaskIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private DispatchTaskService dispatchTaskService;

	private int areaSeq = 0;

	@BeforeEach
	void setUp() {
		for (String table : new String[] { "biz_dispatch_task", "biz_dispatch_plan_item", "biz_dispatch_plan",
				"biz_operation_log", "biz_alert", "biz_battery_swap", "biz_work_order", "biz_inspection",
				"biz_fault_report", "biz_rental", "biz_reservation", "biz_vehicle", "biz_battery", "biz_area" }) {
			this.jdbcTemplate.update("DELETE FROM " + table);
		}
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
		this.areaSeq = 0;
	}

	@Test
	void dispatchTaskLifecycleMovesVehicleAndFailureKeepsInventory() throws Exception {
		String adminToken = login();
		Integer sourceArea = createArea(adminToken, "任务调出站", 40);
		Integer destArea = createArea(adminToken, "任务调入站", 40);
		List<Integer> vehicles = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			vehicles.add(createRentableVehicle(adminToken, "EB-TASK-" + i, sourceArea));
		}
		MvcResult generated = generatePlan(adminToken);
		Integer planId = JsonPath.read(generated.getResponse().getContentAsString(), "$.data.plan.id");
		this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/plans/" + planId + "/confirm", Map.of())
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(post("/api/v1/dispatch/plans/" + planId + "/tasks").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.length()").value(2));
		this.mockMvc
			.perform(post("/api/v1/dispatch/plans/" + planId + "/tasks").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));

		MvcResult listed = this.mockMvc
			.perform(get("/api/v1/dispatch/tasks?page=1&size=20&planId=" + planId).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(2))
			.andReturn();
		List<Integer> taskIds = JsonPath.read(listed.getResponse().getContentAsString(), "$.data.list[*].id");
		List<Integer> vehicleIds = JsonPath.read(listed.getResponse().getContentAsString(), "$.data.list[*].vehicleId");
		Integer firstTaskId = taskIds.get(0);
		Integer firstVehicleId = vehicleIds.get(0);
		Integer secondTaskId = taskIds.get(1);
		Integer secondVehicleId = vehicleIds.get(1);

		this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/tasks/" + firstTaskId + "/assign", Map.of("assigneeId", 102))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.assigneeId").value(102));
		this.mockMvc
			.perform(post("/api/v1/dispatch/tasks/" + firstTaskId + "/start").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));
		this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/tasks/" + firstTaskId + "/complete", Map.of("resultRemark", "已完成转运"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("COMPLETED"))
			.andExpect(jsonPath("$.data.resultRemark").value("已完成转运"));
		assertEquals(destArea.longValue(), this.jdbcTemplate
			.queryForObject("SELECT current_area_id FROM biz_vehicle WHERE id = ?", Long.class, firstVehicleId));

		this.mockMvc
			.perform(post("/api/v1/dispatch/tasks/" + secondTaskId + "/start").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk());
		this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/tasks/" + secondTaskId + "/fail", Map.of("resultRemark", "车辆故障"))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("FAILED"));
		assertEquals(sourceArea.longValue(), this.jdbcTemplate
			.queryForObject("SELECT current_area_id FROM biz_vehicle WHERE id = ?", Long.class, secondVehicleId));

		MvcResult inventory = this.mockMvc
			.perform(get("/api/v1/dispatch/inventory").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andReturn();
		List<Integer> sourceAvailable = JsonPath.read(inventory.getResponse().getContentAsString(),
				"$.data[?(@.areaId == " + sourceArea + ")].available");
		List<Integer> destAvailable = JsonPath.read(inventory.getResponse().getContentAsString(),
				"$.data[?(@.areaId == " + destArea + ")].available");
		assertEquals(3, sourceAvailable.get(0));
		assertEquals(1, destAvailable.get(0));

		String today = LocalDate.now().toString();
		this.mockMvc
			.perform(get("/api/v1/dashboard/overview?startDate=" + today + "&endDate=" + today)
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.dispatchStats.taskCount").value(2))
			.andExpect(jsonPath("$.data.dispatchStats.taskCompletedCount").value(1))
			.andExpect(jsonPath("$.data.dispatchCompletionRate").value(50.0));
	}

	@Test
	void destinationCapacityPreventsInboundDispatch() throws Exception {
		String adminToken = login();
		Integer sourceArea = createArea(adminToken, "容量调出站", 40);
		Integer destArea = createArea(adminToken, "零容量调入站", 0);
		for (int i = 0; i < 4; i++) {
			createRentableVehicle(adminToken, "EB-CAP-" + i, sourceArea);
		}
		this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/plans/generate",
					Map.of("ruleOverrides",
							Map.of("shortageThreshold", 2, "surplusThreshold", 2, "minBatteryLevel", 30)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.plan").doesNotExist())
			.andExpect(jsonPath("$.data.message").value("当前站点库存未达到调度阈值，未生成方案"));
		assertEquals(0, this.jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM biz_dispatch_plan_item WHERE to_area_id = ?", Integer.class, destArea));
	}

	@Test
	void concurrentCompleteAllowsOnlyOneWinner() throws Exception {
		String adminToken = login();
		Integer sourceArea = createArea(adminToken, "并发调出站", 40);
		Integer destArea = createArea(adminToken, "并发调入站", 40);
		for (int i = 0; i < 4; i++) {
			createRentableVehicle(adminToken, "EB-CONCT-" + i, sourceArea);
		}
		MvcResult generated = generatePlan(adminToken);
		Integer planId = JsonPath.read(generated.getResponse().getContentAsString(), "$.data.plan.id");
		this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/plans/" + planId + "/confirm", Map.of())
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		MvcResult created = this.mockMvc
			.perform(post("/api/v1/dispatch/plans/" + planId + "/tasks").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andReturn();
		Integer taskId = JsonPath.read(created.getResponse().getContentAsString(), "$.data[0].id");
		this.mockMvc
			.perform(post("/api/v1/dispatch/tasks/" + taskId + "/start").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk());
		int[] result = ConcurrentTestRunner.run(8, () -> {
			this.dispatchTaskService.complete(taskId.longValue(), "并发完成", 101L);
			return null;
		});
		assertEquals(1, result[0]);
		assertEquals(7, result[1]);
		assertEquals("COMPLETED", this.jdbcTemplate.queryForObject("SELECT status FROM biz_dispatch_task WHERE id = ?",
				String.class, taskId));
		assertEquals(1, this.jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM biz_operation_log WHERE biz_type = 'DISPATCH_TASK' AND biz_id = ? AND action = 'COMPLETE'",
				Integer.class, taskId));
		Long moved = this.jdbcTemplate.queryForObject("SELECT COUNT(*) FROM biz_vehicle WHERE current_area_id = ?",
				Long.class, destArea);
		assertEquals(1L, moved);
	}

	private MvcResult generatePlan(String token) throws Exception {
		return this.mockMvc
			.perform(jsonPost("/api/v1/dispatch/plans/generate",
					Map.of("ruleOverrides",
							Map.of("shortageThreshold", 2, "surplusThreshold", 2, "minBatteryLevel", 30)))
				.header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.plan.items.length()").value(2))
			.andReturn();
	}

	private Integer createArea(String token, String name, Integer capacity) throws Exception {
		double lng = 104.0 + this.areaSeq * 0.01;
		this.areaSeq++;
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("name", name);
		body.put("areaType", "STATION");
		body.put("capacity", capacity);
		body.put("boundary", List.of(Map.of("lng", lng, "lat", 30.0), Map.of("lng", lng + 0.003, "lat", 30.0),
				Map.of("lng", lng + 0.003, "lat", 30.003), Map.of("lng", lng, "lat", 30.003)));
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/areas", body).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Integer createRentableVehicle(String token, String vehicleNo, Integer areaId) throws Exception {
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", Map.of("vehicleNo", vehicleNo, "currentAreaId", areaId))
				.header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		Integer id = JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
		this.jdbcTemplate
			.update("UPDATE biz_vehicle SET battery_level = 80, status = 'AVAILABLE', fault_flag = 0 WHERE id = ?", id);
		return id;
	}

	private String login() throws Exception {
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/auth/login",
					Map.of("username", AuthTestFixture.ADMIN_USERNAME, "password", AuthTestFixture.PASSWORD)))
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
