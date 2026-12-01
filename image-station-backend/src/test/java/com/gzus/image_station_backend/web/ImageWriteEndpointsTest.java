package com.gzus.image_station_backend.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 上传/更名端点集成测试：真实注册登录取 token，校验响应契约、落库与落盘。 */
@SpringBootTest(properties = "app.storage.root=target/test-storage-upload-rename")
@AutoConfigureMockMvc
class ImageWriteEndpointsTest {

	private static final Path STORAGE_ROOT = Path.of("target", "test-storage-upload-rename");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private static String userA;
	private static String userB;
	private static String tokenA;
	private static String tokenB;
	private static long userIdA;
	private static boolean prepared;

	@BeforeAll
	static void uniqueUsernames() {
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		userA = "upload_rename_a_" + suffix;
		userB = "upload_rename_b_" + suffix;
	}

	@BeforeEach
	void ensureAccounts() throws Exception {
		if (prepared) {
			return;
		}
		JsonNode respA = registerAndLogin(userA);
		userIdA = respA.get("user").get("id").asLong();
		tokenA = respA.get("token").asText();
		tokenB = registerAndLogin(userB).get("token").asText();
		prepared = true;
	}

	private JsonNode registerAndLogin(String username) throws Exception {
		String password = "pass1234";
		mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"identifier\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isCreated());
		String body = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"identifier\":\"" + username + "\",\"password\":\"" + password + "\"}"))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return MAPPER.readTree(body);
	}

	private static byte[] png() {
		byte[] data = new byte[12];
		byte[] magic = { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A };
		System.arraycopy(magic, 0, data, 0, 8);
		data[8] = 1;
		data[9] = 2;
		data[10] = 3;
		data[11] = 4;
		return data;
	}

	private static byte[] jpeg(int size) {
		byte[] data = new byte[size];
		data[0] = (byte) 0xFF;
		data[1] = (byte) 0xD8;
		data[2] = (byte) 0xFF;
		return data;
	}

	private JsonNode upload(String token, MockMultipartFile file, String name) throws Exception {
		var request = multipart("/api/images").file(file);
		if (name != null) {
			request = request.param("name", name);
		}
		String body = mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return MAPPER.readTree(body);
	}

	@Test
	void uploadReturnsContractShapeAndPersistsBytes() throws Exception {
		byte[] bytes = jpeg(200);
		JsonNode node = upload(tokenA, new MockMultipartFile("file", "photo.jpg", null, bytes), "峡湾之上");

		List<String> fields = new java.util.ArrayList<>();
		node.fieldNames().forEachRemaining(fields::add);
		java.util.Collections.sort(fields);
		assertEquals(List.of("id", "name", "size", "type", "uploadTime"), fields);
		assertEquals("峡湾之上", node.get("name").asText());
		assertEquals(200, node.get("size").asInt());
		assertEquals("image/jpeg", node.get("type").asText());
		assertTrue(node.get("uploadTime").asText().endsWith("Z"));

		long id = node.get("id").asLong();
		Path stored = STORAGE_ROOT.resolve(String.valueOf(userIdA)).resolve(id + ".jpg");
		assertTrue(Files.isRegularFile(stored), "应按 {userId}/{id}.jpg 落盘");
		assertArrayEquals(bytes, Files.readAllBytes(stored));
		Integer rows = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM images WHERE id = ?", Integer.class, id);
		assertEquals(1, rows);
	}

	@Test
	void blankNameFallsBackToOriginalFilename() throws Exception {
		JsonNode node = upload(tokenA, new MockMultipartFile("file", "C:\\tmp\\IMG_0236.png", null, png()), null);
		assertEquals("IMG_0236.png", node.get("name").asText());
		assertEquals("image/png", node.get("type").asText());
	}

	@Test
	void fakeExtensionRejected415WithoutSideEffects() throws Exception {
		long before = countImages(userA);
		mockMvc.perform(multipart("/api/images").file(new MockMultipartFile("file", "fake.png", null, "text".getBytes()))
				.param("name", "x.png").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
		assertEquals(before, countImages(userA));
	}

	@Test
	void oversizeRejected413() throws Exception {
		long before = countImages(userA);
		mockMvc.perform(multipart("/api/images").file(new MockMultipartFile("file", "big.jpg", null, jpeg(5 * 1024 * 1024 + 1)))
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().is(413))
				.andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
		assertEquals(before, countImages(userA));
	}

	@Test
	void emptyFileRejected400() throws Exception {
		mockMvc.perform(multipart("/api/images").file(new MockMultipartFile("file", "a.png", null, new byte[0]))
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
	}

	@Test
	void invalidNameRejected400() throws Exception {
		mockMvc.perform(multipart("/api/images").file(new MockMultipartFile("file", "a.png", null, png()))
				.param("name", "bad/name").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
	}

	@Test
	void uploadWithoutTokenRejected401() throws Exception {
		mockMvc.perform(multipart("/api/images").file(new MockMultipartFile("file", "a.png", null, png())))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void renameUpdatesNameOnlyAndPersists() throws Exception {
		JsonNode created = upload(tokenA, new MockMultipartFile("file", "a.png", null, png()), "原名.png");
		long id = created.get("id").asLong();

		String body = mockMvc.perform(patch("/api/images/" + id).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\" 新名.png \"}").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("新名.png"))
				.andReturn().getResponse().getContentAsString();
		JsonNode renamed = MAPPER.readTree(body);
		assertEquals(created.get("size").asLong(), renamed.get("size").asLong());
		assertEquals(created.get("type").asText(), renamed.get("type").asText());
		assertEquals(created.get("uploadTime").asText(), renamed.get("uploadTime").asText());
		assertEquals("新名.png", jdbcTemplate.queryForObject("SELECT name FROM images WHERE id = ?", String.class, id));
	}

	@Test
	void renameOtherUsersImageRejected404() throws Exception {
		JsonNode created = upload(tokenB, new MockMultipartFile("file", "b.png", null, png()), "b.png");
		mockMvc.perform(patch("/api/images/" + created.get("id").asLong()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"劫持.png\"}").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
	}

	@Test
	void renameMissingImageRejected404() throws Exception {
		mockMvc.perform(patch("/api/images/99999999").contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"ok.png\"}").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
	}

	@Test
	void renameWithInvalidNameRejected400() throws Exception {
		JsonNode created = upload(tokenA, new MockMultipartFile("file", "a.png", null, png()), "ok.png");
		mockMvc.perform(patch("/api/images/" + created.get("id").asLong()).contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"   \"}").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isBadRequest());
		assertEquals("ok.png", jdbcTemplate.queryForObject("SELECT name FROM images WHERE id = ?", String.class,
				created.get("id").asLong()));
	}

	@Test
	void renameWithoutTokenRejected401() throws Exception {
		mockMvc.perform(patch("/api/images/1").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"x\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void openApiDocumentsMultipartAndErrorResponses() throws Exception {
		String body = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		JsonNode doc = MAPPER.readTree(body);
		JsonNode postOp = doc.at("/paths/~1api~1images/post");
		assertFalse(postOp.isMissingNode(), "OpenAPI 应含 POST /api/images");
		JsonNode form = postOp.at("/requestBody/content/multipart~1form-data");
		assertTrue(form.isObject(), "requestBody 应为 multipart/form-data");
		assertTrue(form.at("/schema/properties/file").isObject(), "应描述 file 字段");
		boolean nameDocumented = form.at("/schema/properties/name").isObject()
				|| postOp.at("/parameters").toString().contains("\"name\"");
		assertTrue(nameDocumented, "应描述 name 字段（form 属性或参数列表）");
		for (String code : List.of("201", "400", "401", "413", "415")) {
			assertFalse(postOp.at("/responses/" + code).isMissingNode(), "POST 应含响应 " + code);
		}
		JsonNode patchOp = doc.at("/paths/~1api~1images~1{id}/patch");
		assertFalse(patchOp.isMissingNode(), "OpenAPI 应含 PATCH /api/images/{id}");
		for (String code : List.of("200", "400", "401", "404")) {
			assertFalse(patchOp.at("/responses/" + code).isMissingNode(), "PATCH 应含响应 " + code);
		}
	}

	private long countImages(String username) {
		Long userId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM images WHERE user_id = ?", Long.class, userId);
	}

}
