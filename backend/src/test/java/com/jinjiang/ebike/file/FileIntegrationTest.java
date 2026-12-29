package com.jinjiang.ebike.file;

import java.nio.charset.StandardCharsets;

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

import com.jinjiang.ebike.support.AuthTestFixture;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FileIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@BeforeEach
	void setUp() {
		this.jdbcTemplate.update("DELETE FROM sys_file");
		new AuthTestFixture(this.jdbcTemplate, this.passwordEncoder).resetAndSeed();
	}

	@Test
	void imageUploadAndAuthenticatedDownloadWork() throws Exception {
		String token = loginAndGetToken();
		byte[] pngBytes = pngBytes();
		MockMultipartFile file = new MockMultipartFile("file", "fault.png", "image/png", pngBytes);
		MvcResult upload = this.mockMvc
			.perform(multipart("/api/v1/files").file(file).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.originalName").value("fault.png"))
			.andExpect(jsonPath("$.data.contentType").value("image/png"))
			.andReturn();
		Integer fileId = JsonPath.read(upload.getResponse().getContentAsString(), "$.data.id");

		this.mockMvc.perform(get("/api/v1/files/" + fileId).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isOk())
			.andExpect(content().contentType(MediaType.IMAGE_PNG))
			.andExpect(content().bytes(pngBytes));
	}

	@Test
	void nonImageUploadIsRejected() throws Exception {
		String token = loginAndGetToken();
		MockMultipartFile file = new MockMultipartFile("file", "note.txt", "text/plain",
				"not-an-image".getBytes(StandardCharsets.UTF_8));
		this.mockMvc.perform(multipart("/api/v1/files").file(file).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	@Test
	void declaredTypeMustMatchFileMagicBytes() throws Exception {
		String token = loginAndGetToken();
		byte[] jpegHeader = new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I',
				'F', 0, 1 };
		MockMultipartFile disguised = new MockMultipartFile("file", "fake.png", "image/png", jpegHeader);
		this.mockMvc
			.perform(multipart("/api/v1/files").file(disguised).header(HttpHeaders.AUTHORIZATION, bearer(token)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value(40001));
	}

	private byte[] pngBytes() {
		byte[] header = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };
		byte[] trailing = "fake-png-body".getBytes(StandardCharsets.UTF_8);
		byte[] result = new byte[header.length + trailing.length];
		System.arraycopy(header, 0, result, 0, header.length);
		System.arraycopy(trailing, 0, result, header.length, trailing.length);
		return result;
	}

	private String loginAndGetToken() throws Exception {
		MvcResult result = this.mockMvc
			.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"username\":\"" + AuthTestFixture.ADMIN_USERNAME + "\",\"password\":\""
						+ AuthTestFixture.PASSWORD + "\"}"))
			.andExpect(status().isOk())
			.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.data.token");
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

}
