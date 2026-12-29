package com.jinjiang.ebike.data;

import java.io.ByteArrayOutputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.alibaba.excel.EasyExcel;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jinjiang.ebike.module.data.dto.BatteryImportRow;
import com.jinjiang.ebike.module.data.dto.UserImportRow;
import com.jinjiang.ebike.module.data.dto.VehicleImportRow;
import com.jinjiang.ebike.support.AuthTestFixture;

import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Stage9ImportAuditIntegrationTest {

	private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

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
	void excelTemplatesAndBatchImportReportRowErrors() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		createArea(adminToken, "导入站", 104.0, 30.0);
		createBattery(adminToken, "BAT-IMP-1");
		this.jdbcTemplate.update(
				"INSERT INTO sys_role (id, code, name, description, status) VALUES (50, 'USER', '师生用户', '测试用户角色', 1)");

		byte[] vehicleTemplate = this.mockMvc
			.perform(get("/api/v1/import/templates/vehicle").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsByteArray();
		assertTrue(vehicleTemplate.length > 0);

		List<VehicleImportRow> vehicleRows = List.of(vehicleRow("IMP-EB-1", "BAT-IMP-1", "导入站"),
				vehicleRow("IMP-EB-2", "BAT-IMP-1", "导入站"), vehicleRow("", null, "导入站"));
		MvcResult vehicleResult = this.mockMvc
			.perform(multipart("/api/v1/import/vehicle")
				.file(xlsxFile("vehicles.xlsx", VehicleImportRow.class, vehicleRows))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(3))
			.andExpect(jsonPath("$.data.success").value(1))
			.andExpect(jsonPath("$.data.failed").value(2))
			.andExpect(jsonPath("$.data.errors[0].row").value(3))
			.andExpect(jsonPath("$.data.errors[1].row").value(4))
			.andReturn();
		assertTrue(vehicleResult.getResponse().getContentAsString().contains("已绑定其他车辆"));
		assertEquals(1, this.jdbcTemplate.queryForObject("SELECT COUNT(*) FROM biz_vehicle", Integer.class));

		BatteryImportRow batteryRow = new BatteryImportRow();
		batteryRow.setBatteryNo("BAT-IMP-2");
		batteryRow.setStatus("IDLE");
		batteryRow.setBatteryLevel(70);
		BatteryImportRow duplicateBattery = new BatteryImportRow();
		duplicateBattery.setBatteryNo("BAT-IMP-1");
		this.mockMvc
			.perform(multipart("/api/v1/import/battery")
				.file(xlsxFile("batteries.xlsx", BatteryImportRow.class, List.of(batteryRow, duplicateBattery)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.success").value(1))
			.andExpect(jsonPath("$.data.failed").value(1));

		UserImportRow userRow = new UserImportRow();
		userRow.setUsername("imp_stu");
		userRow.setDisplayName("导入学生");
		userRow.setPassword("Secret#123");
		userRow.setRoleCode("USER");
		UserImportRow duplicateUser = new UserImportRow();
		duplicateUser.setUsername("imp_stu");
		duplicateUser.setDisplayName("重复");
		duplicateUser.setPassword("Secret#123");
		UserImportRow badRole = new UserImportRow();
		badRole.setUsername("imp_bad");
		badRole.setDisplayName("错误角色");
		badRole.setPassword("Secret#123");
		badRole.setRoleCode("UNKNOWN_ROLE");
		this.mockMvc
			.perform(multipart("/api/v1/import/user")
				.file(xlsxFile("users.xlsx", UserImportRow.class, List.of(userRow, duplicateUser, badRole)))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(3))
			.andExpect(jsonPath("$.data.success").value(1))
			.andExpect(jsonPath("$.data.failed").value(2));
		this.mockMvc.perform(jsonPost("/api/v1/auth/login", Map.of("username", "imp_stu", "password", "Secret#123")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.roles[0]").value("USER"));

		MockMultipartFile csvFile = new MockMultipartFile("file", "vehicles.csv", "text/csv", new byte[] { 1, 2, 3 });
		this.mockMvc
			.perform(multipart("/api/v1/import/vehicle").file(csvFile)
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void auditLogsListKeyOperationsAndRequirePermission() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		createArea(adminToken, "审计站", 104.0, 30.0);
		this.mockMvc
			.perform(get("/api/v1/audit-logs?page=1&size=20&bizType=AREA&action=CREATE")
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1))
			.andExpect(jsonPath("$.data.list[0].bizType").value("AREA"))
			.andExpect(jsonPath("$.data.list[0].action").value("CREATE"));
		String readerToken = login(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);
		this.mockMvc.perform(get("/api/v1/audit-logs").header(HttpHeaders.AUTHORIZATION, bearer(readerToken)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));
		this.jdbcTemplate.update("INSERT INTO sys_permission (id, code, name, permission_type, sort_order, status) "
				+ "VALUES (901, 'audit:read', '查看审计日志', 'API', 0, 1)");
		this.jdbcTemplate.update("INSERT INTO sys_role_permission (role_id, permission_id) VALUES (2, 901)");
		String refreshedReader = login(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);
		this.mockMvc.perform(get("/api/v1/audit-logs").header(HttpHeaders.AUTHORIZATION, bearer(refreshedReader)))
			.andExpect(status().isOk());
	}

	@Test
	void demoResetClearsBusinessTablesAndRequiresAdmin() throws Exception {
		String adminToken = login(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "演示站", 104.0, 30.0);
		this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", Map.of("vehicleNo", "DEMO-TEST-1", "currentAreaId", areaId))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		String readerToken = login(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);
		this.mockMvc
			.perform(post("/api/v1/admin/demo-data/reset").header(HttpHeaders.AUTHORIZATION, bearer(readerToken)))
			.andExpect(status().isForbidden());
		this.mockMvc
			.perform(post("/api/v1/admin/demo-data/reset").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk());
		assertEquals(0, this.jdbcTemplate.queryForObject("SELECT COUNT(*) FROM biz_area", Integer.class));
		assertEquals(0, this.jdbcTemplate.queryForObject("SELECT COUNT(*) FROM biz_vehicle", Integer.class));
		assertTrue(this.jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class) >= 4);
	}

	private VehicleImportRow vehicleRow(String vehicleNo, String batteryNo, String areaName) {
		VehicleImportRow row = new VehicleImportRow();
		row.setVehicleNo(vehicleNo);
		row.setBatteryNo(batteryNo);
		row.setAreaName(areaName);
		return row;
	}

	private <T> MockMultipartFile xlsxFile(String filename, Class<T> clazz, List<T> rows) {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		EasyExcel.write(output, clazz).sheet("data").doWrite(rows);
		return new MockMultipartFile("file", filename, XLSX, output.toByteArray());
	}

	private Integer createArea(String token, String name, double lng, double lat) throws Exception {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("name", name);
		body.put("areaType", "STATION");
		body.put("boundary", List.of(Map.of("lng", lng, "lat", lat), Map.of("lng", lng + 0.002, "lat", lat),
				Map.of("lng", lng + 0.002, "lat", lat + 0.002), Map.of("lng", lng, "lat", lat + 0.002)));
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/areas", body).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private void createBattery(String token, String batteryNo) throws Exception {
		this.mockMvc
			.perform(jsonPost("/api/v1/batteries", Map.of("batteryNo", batteryNo, "status", "IDLE"))
				.header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk());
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

	private String bearer(String token) {
		return "Bearer " + token;
	}

}
