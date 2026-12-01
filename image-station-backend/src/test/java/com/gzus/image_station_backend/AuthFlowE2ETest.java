package com.gzus.image_station_backend;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzus.image_station_backend.repository.UserRepository;

/** 端到端认证流（真实 MySQL）：注册→登录→profile→401 边界→logout。 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowE2ETest {

	private static final String USERNAME = "e2e" + (System.currentTimeMillis() % 100000000L);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserRepository userRepository;

	private final ObjectMapper objectMapper = new ObjectMapper();

	@AfterEach
	void cleanup() {
		userRepository.findByUsername(USERNAME).ifPresent(userRepository::delete);
	}

	@Test
	void fullAuthFlow() throws Exception {
		// 1. 注册（用户名注册，email 应为空字符串）
		mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(body(USERNAME, "secret123")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.username").value(USERNAME))
				.andExpect(jsonPath("$.email").value(""));

		// 2. 重复用户名注册 → 409
		mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(body(USERNAME, "secret123")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("USERNAME_EXISTS"));

		// 3. 错误密码登录 → 401 INVALID_CREDENTIALS
		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(body(USERNAME, "wrong-pass")))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

		// 4. 登录成功取 token
		MvcResult login = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(body(USERNAME.toUpperCase(), "secret123")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.user.username").value(USERNAME))
				.andExpect(jsonPath("$.token").isNotEmpty())
				.andReturn();
		String token = objectMapper.readTree(login.getResponse().getContentAsString()).get("token").asText();

		// 5. 带 token 访问 profile 返回本人
		mockMvc.perform(get("/api/auth/profile").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value(USERNAME));

		// 6. 无 token / 坏 token 访问 profile → 401 UNAUTHORIZED
		mockMvc.perform(get("/api/auth/profile"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mockMvc.perform(get("/api/auth/profile").header("Authorization", "Bearer not.a.jwt"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

		// 7. 退出登录 → 204 无响应体
		MvcResult logout = mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent())
				.andReturn();
		assertTrue(logout.getResponse().getContentAsString().isEmpty(), "logout 应无响应体");

		// 8. 数据库中存储的是 BCrypt 哈希而非明文
		assertTrue(userRepository.findByUsername(USERNAME).orElseThrow()
				.getPasswordHash().startsWith("$2a$"));
	}

	private static String body(String identifier, String password) throws Exception {
		JsonNode node = new ObjectMapper().valueToTree(java.util.Map.of("identifier", identifier, "password", password));
		return node.toString();
	}

}
