package com.gzus.image_station_backend.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.repository.ImageRepository;
import com.gzus.image_station_backend.storage.ImageStorage;

/** 内容/下载端点集成测试：真实注册登录取 token，仓储+存储直接造数，校验缩放、304、文件名与 404/401。 */
@SpringBootTest(properties = "app.storage.root=target/test-storage-content-download")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ImageContentEndpointsTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();
	private static final Path STORAGE_ROOT = Path.of("target", "test-storage-content-download");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private ImageRepository imageRepository;

	@Autowired
	private ImageStorage imageStorage;

	private String userA;
	private String userB;
	private String tokenA;
	private String tokenB;
	private long userIdA;
	private long userIdB;
	private boolean prepared;

	@BeforeAll
	void uniqueUsernames() {
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		userA = "content_download_a_" + suffix;
		userB = "content_download_b_" + suffix;
	}

	@BeforeEach
	void ensureAccounts() throws Exception {
		if (prepared) {
			return;
		}
		JsonNode respA = registerAndLogin(userA);
		userIdA = respA.get("user").get("id").asLong();
		tokenA = respA.get("token").asText();
		JsonNode respB = registerAndLogin(userB);
		userIdB = respB.get("user").get("id").asLong();
		tokenB = respB.get("token").asText();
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

	private static byte[] jpeg(int width, int height) throws Exception {
		BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.fillRect(0, 0, width / 2, height);
		g.dispose();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		return out.toByteArray();
	}

	/** 造一张图：元数据入仓储；saveFile=false 模拟"元数据在、文件丢"。 */
	private Image seed(long userId, String name, String mime, byte[] bytes, boolean saveFile) {
		Image image = new Image();
		image.setUserId(userId);
		image.setName(name);
		image.setSize((long) bytes.length);
		image.setType(mime);
		image.setUploadTime(Instant.now());
		Image saved = imageRepository.save(image);
		if (saveFile) {
			imageStorage.save(userId, saved.getId(), mime, bytes);
		}
		return saved;
	}

	private MockHttpServletResponse fetch(String token, String url) throws Exception {
		var request = get(url);
		if (token != null) {
			request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		return mockMvc.perform(request).andReturn().getResponse();
	}

	private long countStoredFiles(long userId) throws Exception {
		Path dir = STORAGE_ROOT.resolve(String.valueOf(userId));
		if (!Files.isDirectory(dir)) {
			return 0;
		}
		try (Stream<Path> s = Files.list(dir)) {
			return s.count();
		}
	}

	@AfterAll
	void cleanup() {
		jdbcTemplate.update("DELETE FROM images WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'content_download_%')");
		jdbcTemplate.update("DELETE FROM users WHERE username LIKE 'content_download_%'");
		try {
			if (Files.exists(STORAGE_ROOT)) {
				try (Stream<Path> s = Files.walk(STORAGE_ROOT)) {
					for (Path p : s.sorted(java.util.Comparator.reverseOrder()).toList()) {
						Files.deleteIfExists(p);
					}
				}
			}
		} catch (Exception ignored) {
		}
	}

	@Test
	void originalContentMatchesStoredBytesAndCacheHeaders() throws Exception {
		byte[] bytes = jpeg(960, 640);
		Image image = seed(userIdA, "a.jpg", "image/jpeg", bytes, true);

		MockHttpServletResponse resp = fetch(tokenA, "/api/images/" + image.getId() + "/content");
		assertEquals(200, resp.getStatus());
		assertEquals("image/jpeg", resp.getContentType());
		assertArrayEquals(bytes, resp.getContentAsByteArray());
		assertEquals("private", resp.getHeader(HttpHeaders.CACHE_CONTROL));
		assertNotNull(resp.getHeader(HttpHeaders.ETAG), "content 端点应带 ETag");
	}

	@Test
	void whitelistedWidthScalesWithoutNewStorageFiles() throws Exception {
		byte[] bytes = jpeg(960, 640);
		Image image = seed(userIdA, "v.jpg", "image/jpeg", bytes, true);
		long before = countStoredFiles(userIdA);

		MockHttpServletResponse resp = fetch(tokenA, "/api/images/" + image.getId() + "/content?width=160");
		assertEquals(200, resp.getStatus());
		assertEquals("image/jpeg", resp.getContentType());
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(resp.getContentAsByteArray()));
		assertNotNull(decoded);
		assertEquals(160, decoded.getWidth());
		assertFalse(java.util.Arrays.equals(bytes, resp.getContentAsByteArray()), "变体应不同于原图");
		assertEquals(before, countStoredFiles(userIdA), "缩放不得新增存储文件");
	}

	@Test
	void invalidWidthFallsBackToOriginalBytes() throws Exception {
		byte[] bytes = jpeg(960, 640);
		Image image = seed(userIdA, "f.jpg", "image/jpeg", bytes, true);
		for (String width : List.of("abc", "320")) {
			MockHttpServletResponse resp = fetch(tokenA, "/api/images/" + image.getId() + "/content?width=" + width);
			assertEquals(200, resp.getStatus(), "非法 width 应回落原图而非 400");
			assertArrayEquals(bytes, resp.getContentAsByteArray());
		}
	}

	@Test
	void eTagConditionalRequestReturns304WithoutBody() throws Exception {
		Image image = seed(userIdA, "t.jpg", "image/jpeg", jpeg(960, 640), true);
		String etag = fetch(tokenA, "/api/images/" + image.getId() + "/content").getHeader(HttpHeaders.ETAG);
		assertNotNull(etag);

		MockHttpServletResponse resp = mockMvc.perform(get("/api/images/" + image.getId() + "/content")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
				.header(HttpHeaders.IF_NONE_MATCH, etag)).andExpect(status().isNotModified()).andReturn()
				.getResponse();
		assertEquals(0, resp.getContentAsByteArray().length, "304 不应有响应体");
	}

	@Test
	void foreignMissingAndGoneAllReturn404() throws Exception {
		Image foreign = seed(userIdB, "b.jpg", "image/jpeg", jpeg(160, 160), true);
		Image gone = seed(userIdA, "gone.jpg", "image/jpeg", jpeg(160, 160), false);

		for (String url : List.of("/api/images/" + foreign.getId() + "/content", "/api/images/99999999/content",
				"/api/images/" + gone.getId() + "/content")) {
			MockHttpServletResponse resp = fetch(tokenA, url);
			assertEquals(404, resp.getStatus(), url);
			assertEquals("IMAGE_NOT_FOUND", MAPPER.readTree(resp.getContentAsString()).get("code").asText(), url);
		}
	}

	@Test
	void contentWithoutTokenRejected401() throws Exception {
		mockMvc.perform(get("/api/images/1/content")).andExpect(status().isUnauthorized());
	}

	@Test
	void downloadChineseNameUsesRfc5987AndMatchesStoredBytes() throws Exception {
		byte[] bytes = jpeg(960, 640);
		Image image = seed(userIdA, "峡湾之上", "image/jpeg", bytes, true);

		MockHttpServletResponse resp = fetch(tokenA, "/api/images/" + image.getId() + "/download");
		assertEquals(200, resp.getStatus());
		assertEquals("image/jpeg", resp.getContentType());
		assertArrayEquals(bytes, resp.getContentAsByteArray());
		String disposition = resp.getHeader(HttpHeaders.CONTENT_DISPOSITION);
		assertTrue(disposition.contains("attachment"), disposition);
		assertTrue(disposition.contains("filename*=UTF-8''"), disposition);
		String encoded = disposition.substring(disposition.indexOf("filename*=UTF-8''") + "filename*=UTF-8''".length())
				.split(";")[0];
		assertEquals("峡湾之上.jpg", URLDecoder.decode(encoded, StandardCharsets.UTF_8));
	}

	@Test
	void downloadKeepsExistingExtension() throws Exception {
		Image image = seed(userIdA, "IMG_0236.png", "image/png", jpeg(160, 160), true);
		String disposition = fetch(tokenA, "/api/images/" + image.getId() + "/download")
				.getHeader(HttpHeaders.CONTENT_DISPOSITION);
		assertTrue(disposition.contains("IMG_0236.png"), disposition);
		assertFalse(disposition.contains(".png.jpg"), "已有扩展名不应重复补: " + disposition);
	}

	@Test
	void downloadReturnsOriginalNotVariant() throws Exception {
		byte[] bytes = jpeg(960, 640);
		Image image = seed(userIdA, "d.jpg", "image/jpeg", bytes, true);

		byte[] variant = fetch(tokenA, "/api/images/" + image.getId() + "/content?width=160")
				.getContentAsByteArray();
		MockHttpServletResponse resp = fetch(tokenA, "/api/images/" + image.getId() + "/download");
		assertArrayEquals(bytes, resp.getContentAsByteArray(), "下载必须是原图字节");
		assertFalse(java.util.Arrays.equals(resp.getContentAsByteArray(), variant));
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(resp.getContentAsByteArray()));
		assertEquals(960, decoded.getWidth(), "下载解码尺寸应等于原图");
	}

	@Test
	void downloadForeignRejected404AndWithoutToken401() throws Exception {
		Image foreign = seed(userIdB, "fb.jpg", "image/jpeg", jpeg(160, 160), true);
		mockMvc.perform(get("/api/images/" + foreign.getId() + "/download")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
		mockMvc.perform(get("/api/images/1/download")).andExpect(status().isUnauthorized());
	}

	@Test
	void openApiDocumentsContentAndDownload() throws Exception {
		String body = fetch(tokenA, "/v3/api-docs").getContentAsString();
		JsonNode doc = MAPPER.readTree(body);

		JsonNode contentOp = doc.at("/paths/~1api~1images~1{id}~1content/get");
		assertFalse(contentOp.isMissingNode(), "content 端点应在 OpenAPI 文档");
		List<String> paramNames = new ArrayList<>();
		contentOp.path("parameters").forEach(p -> paramNames.add(p.get("name").asText()));
		assertTrue(paramNames.contains("width"), "width 参数应被文档化");
		JsonNode content200 = contentOp.at("/responses/200/content");
		List<String> mediaTypes = new ArrayList<>();
		content200.fieldNames().forEachRemaining(mediaTypes::add);
		assertTrue(mediaTypes.stream().allMatch(m -> m.startsWith("image/")), "content 应为 image/* 响应: " + mediaTypes);

		JsonNode downloadOp = doc.at("/paths/~1api~1images~1{id}~1download/get");
		assertFalse(downloadOp.isMissingNode(), "download 端点应在 OpenAPI 文档");
		JsonNode binarySchema = downloadOp.at("/responses/200/content/application~1octet-stream/schema");
		assertEquals("binary", binarySchema.path("format").asText(), "download 应为二进制流 schema");
		assertTrue(downloadOp.at("/responses/404").isObject(), "download 404 应被文档化");
	}

}
