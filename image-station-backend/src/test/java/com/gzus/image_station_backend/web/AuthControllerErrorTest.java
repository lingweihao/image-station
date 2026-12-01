package com.gzus.image_station_backend.web;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import com.gzus.image_station_backend.entity.User;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.service.AuthService;

@SpringBootTest
@AutoConfigureMockMvc
class AuthControllerErrorTest {

	@MockitoBean
	AuthService authService;

	@Autowired
	private MockMvc mockMvc;

	private static String json(String identifier, String password) throws Exception {
		return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
				java.util.Map.of("identifier", identifier, "password", password));
	}

	private static User user() {
		User user = new User();
		user.setId(7L);
		user.setUsername("alice");
		user.setEmail(null);
		user.setCreatedAt(Instant.parse("2026-11-07T10:00:00Z"));
		return user;
	}

	@Test
	void registerSuccessReturns201WithEmptyEmail() throws Exception {
		when(authService.register("alice", "secret123")).thenReturn(user());
		mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(json("alice", "secret123")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(7))
				.andExpect(jsonPath("$.username").value("alice"))
				.andExpect(jsonPath("$.email").value(""))
				.andExpect(jsonPath("$.password").doesNotExist())
				.andExpect(jsonPath("$.passwordHash").doesNotExist());
	}

	@Test
	void registerBlankIdentifierReturns400() throws Exception {
		mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(json("", "secret123")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
	}

	@Test
	void registerConflictCodesMapped() throws Exception {
		org.mockito.Mockito.doThrow(ApiException.emailExists()).when(authService).register(anyString(), anyString());
		mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(json("a@b.co", "secret123")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("EMAIL_EXISTS"));

		org.mockito.Mockito.doThrow(ApiException.usernameExists()).when(authService).register(anyString(), anyString());
		mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(json("alice", "secret123")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("USERNAME_EXISTS"));
	}

	@Test
	void loginInvalidCredentialsReturns401() throws Exception {
		when(authService.login(anyString(), anyString())).thenThrow(ApiException.invalidCredentials());
		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json("alice", "bad")))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	void protectedEndpointsWithoutTokenReturn401Json() throws Exception {
		mockMvc.perform(get("/api/auth/profile"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mockMvc.perform(post("/api/auth/logout"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void helloRemainsPublic() throws Exception {
		mockMvc.perform(get("/hello")).andExpect(status().isOk());
	}

}
