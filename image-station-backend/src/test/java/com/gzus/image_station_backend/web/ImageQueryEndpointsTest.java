package com.gzus.image_station_backend.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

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
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.repository.ImageRepository;

/** 列表/详情端点集成测试：真实注册登录取 token，直灌图片校验分页、排序、隔离、400/404/401 与 OpenAPI 契约。 */
@SpringBootTest(properties = "app.storage.root=target/test-storage-list-detail")
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ImageQueryEndpointsTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();
	private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private ImageRepository imageRepository;

	private String userA;
	private String userB;
	private String userC;
	private String tokenA;
	private String tokenB;
	private String tokenC;
	private long userIdA;
	private long userIdB;
	private boolean prepared;

	/** A 的 20 张按预期排序后的 id 序列（uploadTime 倒序、同刻 id 倒序）。 */
	private List<Long> orderedA = new ArrayList<>();

	/** A 的图片序号 i → 落库生成的 id。 */
	private final long[] idByIndex = new long[21];

	@BeforeAll
	void uniqueUsernames() {
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		userA = "list_detail_a_" + suffix;
		userB = "list_detail_b_" + suffix;
		userC = "list_detail_c_" + suffix;
	}

	@BeforeEach
	void ensureAccountsAndData() throws Exception {
		if (prepared) {
			return;
		}
		JsonNode respA = registerAndLogin(userA);
		userIdA = respA.get("user").get("id").asLong();
		tokenA = respA.get("token").asText();
		JsonNode respB = registerAndLogin(userB);
		userIdB = respB.get("user").get("id").asLong();
		tokenB = respB.get("token").asText();
		tokenC = registerAndLogin(userC).get("token").asText();

		// A：20 张，含两处并列时刻（第 5/6 张同刻、第 10/11/12 张同刻）
		List<Image> aImages = new ArrayList<>();
		for (int i = 1; i <= 20; i++) {
			Instant uploadTime = switch (i) {
			case 6 -> BASE.plusSeconds(5 * 60); // 与 5 并列
			case 11, 12 -> BASE.plusSeconds(10 * 60); // 与 10 并列
			default -> BASE.plusSeconds(i * 60L);
			};
			Image saved = seedImage(userIdA, "a_" + i + ".png", uploadTime);
			idByIndex[i] = saved.getId();
			aImages.add(saved);
		}
		orderedA = aImages.stream()
				.sorted(Comparator.comparing(Image::getUploadTime).reversed().thenComparing(Image::getId,
						Comparator.reverseOrder()))
				.map(Image::getId).toList();

		// B：25 张，验证用户隔离时 A 的计数不受影响
		for (int i = 1; i <= 25; i++) {
			seedImage(userIdB, "b_" + i + ".png", BASE.plusSeconds(i * 60L));
		}
		prepared = true;
	}

	private Image seedImage(long userId, String name, Instant uploadTime) {
		Image image = new Image();
		image.setUserId(userId);
		image.setName(name);
		image.setSize(1024L);
		image.setType("image/png");
		image.setUploadTime(uploadTime);
		return imageRepository.save(image);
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

	private JsonNode list(String token, String query) throws Exception {
		String url = "/api/images" + (query == null || query.isEmpty() ? "" : "?" + query);
		var request = get(url);
		if (token != null) {
			request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		String body = mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
		return MAPPER.readTree(body);
	}

	private List<Long> contentIds(JsonNode page) {
		List<Long> ids = new ArrayList<>();
		page.get("content").forEach(node -> ids.add(node.get("id").asLong()));
		return ids;
	}

	@AfterAll
	void cleanup() {
		jdbcTemplate.update("DELETE FROM images WHERE user_id IN (SELECT id FROM users WHERE username LIKE 'list_detail_%')");
		jdbcTemplate.update("DELETE FROM users WHERE username LIKE 'list_detail_%'");
	}

	@Test
	void defaultFirstPageHas12Of20WithEnvelope() throws Exception {
		JsonNode page = list(tokenA, null);
		assertEquals(20, page.get("totalElements").asInt());
		assertEquals(2, page.get("totalPages").asInt());
		assertEquals(1, page.get("currentPage").asInt());
		assertEquals(12, page.get("size").asInt());
		assertEquals(orderedA.subList(0, 12), contentIds(page));
	}

	@Test
	void tiedUploadTimesAreAdjacentOrderedByIdDesc() throws Exception {
		JsonNode page = list(tokenA, "page=1&size=50");
		List<Long> ids = contentIds(page);
		// 10/11/12 同刻：应相邻且 id 倒序
		int pos12 = ids.indexOf(idByIndex[12]);
		assertEquals(List.of(idByIndex[12], idByIndex[11], idByIndex[10]), ids.subList(pos12, pos12 + 3));
		// 5/6 同刻：应相邻且 id 倒序
		int pos6 = ids.indexOf(idByIndex[6]);
		assertEquals(List.of(idByIndex[6], idByIndex[5]), ids.subList(pos6, pos6 + 2));
		// 整体 uploadTime 倒序：i=20（最新）在最前，i=1（最旧）在最后
		assertEquals(idByIndex[20], ids.get(0).longValue());
		assertEquals(idByIndex[1], ids.get(19).longValue());
	}

	@Test
	void secondPageWithSmallSizeReturnsItems7to12() throws Exception {
		JsonNode page = list(tokenA, "page=2&size=6");
		assertEquals(orderedA.subList(6, 12), contentIds(page));
		assertEquals(2, page.get("currentPage").asInt());
		assertEquals(6, page.get("size").asInt());
		assertEquals(20, page.get("totalElements").asInt());
		assertEquals(4, page.get("totalPages").asInt());
	}

	@Test
	void pageBeyondLastReturnsEmptyContentWithCorrectCounts() throws Exception {
		JsonNode page = list(tokenA, "page=9&size=12");
		assertTrue(page.get("content").isArray());
		assertEquals(0, page.get("content").size());
		assertEquals(20, page.get("totalElements").asInt());
		assertEquals(2, page.get("totalPages").asInt());
		assertEquals(9, page.get("currentPage").asInt());
	}

	@Test
	void invalidPaginationParamsRejected400() throws Exception {
		for (String query : List.of("page=0", "size=51", "size=abc", "page=1.5", "size=0")) {
			mockMvc.perform(get("/api/images?" + query).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
					.andExpect(jsonPath("$.message").isString());
		}
	}

	@Test
	void listWithoutTokenRejected401() throws Exception {
		mockMvc.perform(get("/api/images")).andExpect(status().isUnauthorized());
	}

	@Test
	void userIsolationOnlyOwnImagesAndCounts() throws Exception {
		JsonNode page = list(tokenA, "page=1&size=50");
		assertEquals(20, page.get("totalElements").asInt());
		assertEquals(20, contentIds(page).size());
		assertTrue(contentIds(page).containsAll(orderedA) && orderedA.containsAll(contentIds(page)));

		JsonNode bPage = list(tokenB, "page=1&size=50");
		assertEquals(25, bPage.get("totalElements").asInt());
	}

	@Test
	void emptyLibraryForNewUser() throws Exception {
		JsonNode page = list(tokenC, null);
		assertEquals(0, page.get("totalElements").asInt());
		assertEquals(0, page.get("totalPages").asInt());
		assertEquals(0, page.get("content").size());
	}

	@Test
	void detailReturnsExactlyFiveFieldsMatchingDb() throws Exception {
		long id = orderedA.get(0);
		String body = mockMvc.perform(get("/api/images/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		JsonNode node = MAPPER.readTree(body);
		List<String> fields = new ArrayList<>();
		node.fieldNames().forEachRemaining(fields::add);
		java.util.Collections.sort(fields);
		assertEquals(List.of("id", "name", "size", "type", "uploadTime"), fields);

		var row = jdbcTemplate.queryForRowSet(
				"SELECT name, size, type, upload_time FROM images WHERE id = ?", id);
		assertTrue(row.next());
		assertEquals(row.getString("name"), node.get("name").asText());
		assertEquals(row.getLong("size"), node.get("size").asLong());
		assertEquals(row.getString("type"), node.get("type").asText());
	}

	@Test
	void detailOfOtherUsersImageRejected404() throws Exception {
		Long foreignId = jdbcTemplate.queryForObject(
				"SELECT id FROM images WHERE user_id = ? LIMIT 1", Long.class, userIdB);
		mockMvc.perform(get("/api/images/" + foreignId).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
	}

	@Test
	void detailOfMissingImageRejected404() throws Exception {
		mockMvc.perform(get("/api/images/99999999").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
	}

	@Test
	void detailWithoutTokenRejected401() throws Exception {
		mockMvc.perform(get("/api/images/1")).andExpect(status().isUnauthorized());
	}

	@Test
	void openApiDocumentsListAndDetail() throws Exception {
		String body = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString();
		JsonNode doc = MAPPER.readTree(body);

		JsonNode listOp = doc.at("/paths/~1api~1images/get");
		assertFalse(listOp.isMissingNode(), "GET /api/images 应出现在 OpenAPI 文档");
		List<String> paramNames = new ArrayList<>();
		listOp.path("parameters").forEach(p -> paramNames.add(p.get("name").asText()));
		assertTrue(paramNames.contains("page"), "page 参数应被文档化");
		assertTrue(paramNames.contains("size"), "size 参数应被文档化");
		assertTrue(listOp.at("/responses/200").isObject(), "列表 200 响应应被文档化");

		JsonNode envelope = doc.at("/components/schemas/ImagePageResponse/properties");
		List<String> envelopeFields = new ArrayList<>();
		envelope.fieldNames().forEachRemaining(envelopeFields::add);
		assertTrue(envelopeFields.containsAll(List.of("content", "totalElements", "totalPages", "currentPage", "size")),
				"分页信封五字段应被文档化，实际: " + envelopeFields);

		JsonNode detailOp = doc.at("/paths/~1api~1images~1{id}/get");
		assertFalse(detailOp.isMissingNode(), "GET /api/images/{id} 应出现在 OpenAPI 文档");
		assertTrue(detailOp.at("/responses/200").isObject(), "详情 200 响应应被文档化");
		assertTrue(detailOp.at("/responses/404").isObject(), "详情 404 响应应被文档化");
	}

}
