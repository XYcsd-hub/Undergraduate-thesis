package com.jinjiang.ebike.rental;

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

import com.jinjiang.ebike.module.rental.service.ReservationService;
import com.jinjiang.ebike.support.AuthTestFixture;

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
class F03RentalIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private ReservationService reservationService;

	@BeforeEach
	void setUp() {
		this.jdbcTemplate.update("DELETE FROM biz_alert");
		this.jdbcTemplate.update("DELETE FROM biz_rental");
		this.jdbcTemplate.update("DELETE FROM biz_reservation");
		this.jdbcTemplate.update("DELETE FROM biz_vehicle");
		this.jdbcTemplate.update("DELETE FROM biz_battery");
		this.jdbcTemplate.update("DELETE FROM biz_area");
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
	}

	@Test
	void reservationRentAndReturnFlowWithViolationRecord() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		String readerToken = loginAndGetToken(AuthTestFixture.READER_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "租还站", "STATION");
		Integer vehicleId = createVehicle(adminToken, "EB-RENT-1", areaId);

		this.mockMvc
			.perform(jsonPost("/api/v1/reservations", Map.of("vehicleId", vehicleId)).header(HttpHeaders.AUTHORIZATION,
					bearer(readerToken)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value(40301));

		MvcResult reservationResult = this.mockMvc
			.perform(jsonPost("/api/v1/reservations", Map.of("vehicleId", vehicleId)).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("ACTIVE"))
			.andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
			.andReturn();
		Integer reservationId = JsonPath.read(reservationResult.getResponse().getContentAsString(), "$.data.id");
		assertEquals("RESERVED", vehicleStatus(vehicleId));

		this.mockMvc
			.perform(jsonPost("/api/v1/reservations", Map.of("vehicleId", vehicleId)).header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40901));

		MvcResult rentalResult = this.mockMvc
			.perform(jsonPost("/api/v1/rentals", Map.of("vehicleId", vehicleId, "reservationId", reservationId))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
			.andReturn();
		Integer rentalId = JsonPath.read(rentalResult.getResponse().getContentAsString(), "$.data.id");
		assertEquals("IN_USE", vehicleStatus(vehicleId));
		assertEquals("CONVERTED", this.jdbcTemplate.queryForObject("SELECT status FROM biz_reservation WHERE id = ?",
				String.class, reservationId));

		this.mockMvc
			.perform(jsonPost("/api/v1/rentals/" + rentalId + "/finish", pointBody(104.085, 30.555))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.withinAllowedArea").value(true))
			.andExpect(jsonPath("$.data.areaId").value(areaId))
			.andExpect(jsonPath("$.data.message").value("还车成功"));
		assertEquals("AVAILABLE", vehicleStatus(vehicleId));
		assertEquals(areaId.longValue(), currentAreaId(vehicleId));

		this.mockMvc
			.perform(jsonPost("/api/v1/rentals/" + rentalId + "/finish", pointBody(104.085, 30.555))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40902));

		MvcResult secondRental = this.mockMvc.perform(jsonPost("/api/v1/rentals", Map.of("vehicleId", vehicleId))
			.header(HttpHeaders.AUTHORIZATION, bearer(adminToken))).andExpect(status().isOk()).andReturn();
		Integer secondRentalId = JsonPath.read(secondRental.getResponse().getContentAsString(), "$.data.id");
		MvcResult finishResult = this.mockMvc
			.perform(jsonPost("/api/v1/rentals/" + secondRentalId + "/finish", pointBody(104.2, 30.6))
				.header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.withinAllowedArea").value(false))
			.andExpect(jsonPath("$.data.alertId").isNotEmpty())
			.andReturn();
		Integer alertId = JsonPath.read(finishResult.getResponse().getContentAsString(), "$.data.alertId");
		assertNotNull(alertId);
		assertEquals("ILLEGAL_PARKING", this.jdbcTemplate
			.queryForObject("SELECT alert_type FROM biz_alert WHERE id = ?", String.class, alertId));
		assertEquals("AVAILABLE", vehicleStatus(vehicleId));
		assertEquals(null, currentAreaId(vehicleId));

		this.mockMvc
			.perform(get("/api/v1/rentals?page=1&size=20").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(2));
		this.mockMvc
			.perform(get("/api/v1/reservations?page=1&size=20&status=CONVERTED").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.total").value(1));
	}

	@Test
	void cancellingAndExpiringReservationsReleaseVehicle() throws Exception {
		String adminToken = loginAndGetToken(AuthTestFixture.ADMIN_USERNAME, AuthTestFixture.PASSWORD);
		Integer areaId = createArea(adminToken, "预约释放站", "STATION");
		Integer vehicleId = createVehicle(adminToken, "EB-EXPIRE-1", areaId);

		MvcResult first = this.mockMvc.perform(jsonPost("/api/v1/reservations", Map.of("vehicleId", vehicleId))
			.header(HttpHeaders.AUTHORIZATION, bearer(adminToken))).andExpect(status().isOk()).andReturn();
		Integer firstReservationId = JsonPath.read(first.getResponse().getContentAsString(), "$.data.id");
		this.mockMvc
			.perform(post("/api/v1/reservations/" + firstReservationId + "/cancel").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("CANCELLED"));
		assertEquals("AVAILABLE", vehicleStatus(vehicleId));

		this.mockMvc
			.perform(post("/api/v1/reservations/" + firstReservationId + "/cancel").header(HttpHeaders.AUTHORIZATION,
					bearer(adminToken)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value(40902));

		MvcResult second = this.mockMvc.perform(jsonPost("/api/v1/reservations", Map.of("vehicleId", vehicleId))
			.header(HttpHeaders.AUTHORIZATION, bearer(adminToken))).andExpect(status().isOk()).andReturn();
		Integer secondReservationId = JsonPath.read(second.getResponse().getContentAsString(), "$.data.id");
		this.jdbcTemplate.update(
				"UPDATE biz_reservation SET expires_at = DATE_SUB(NOW(), INTERVAL 1 MINUTE) WHERE id = ?",
				secondReservationId);
		assertEquals(1, this.reservationService.expireDueReservations());
		assertEquals("EXPIRED", this.jdbcTemplate.queryForObject("SELECT status FROM biz_reservation WHERE id = ?",
				String.class, secondReservationId));
		assertEquals("AVAILABLE", vehicleStatus(vehicleId));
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

	private Integer createVehicle(String token, String vehicleNo, Integer areaId) throws Exception {
		Map<String, Object> body = Map.of("vehicleNo", vehicleNo, "currentAreaId", areaId);
		MvcResult result = this.mockMvc
			.perform(jsonPost("/api/v1/vehicles", body).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.id");
	}

	private Map<String, Object> pointBody(double longitude, double latitude) {
		return Map.of("longitude", longitude, "latitude", latitude);
	}

	private String vehicleStatus(Integer vehicleId) {
		return this.jdbcTemplate.queryForObject("SELECT status FROM biz_vehicle WHERE id = ?", String.class, vehicleId);
	}

	private Long currentAreaId(Integer vehicleId) {
		return this.jdbcTemplate.queryForObject("SELECT current_area_id FROM biz_vehicle WHERE id = ?", Long.class,
				vehicleId);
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
