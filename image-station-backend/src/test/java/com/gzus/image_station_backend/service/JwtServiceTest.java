package com.gzus.image_station_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.gzus.image_station_backend.entity.User;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;

class JwtServiceTest {

	private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

	private static User user(long id, String username) {
		User user = new User();
		user.setId(id);
		user.setUsername(username);
		return user;
	}

	@Test
	void issueAndParseRoundTrip() {
		JwtService jwtService = new JwtService(SECRET, Duration.ofHours(24));
		String token = jwtService.issue(user(42L, "alice"));
		JwtService.AuthPrincipal principal = jwtService.parse(token);
		assertEquals(42L, principal.id());
		assertEquals("alice", principal.username());
	}

	@Test
	void tamperedSignatureRejected() {
		JwtService jwtService = new JwtService(SECRET, Duration.ofHours(24));
		String token = jwtService.issue(user(1L, "bob"));
		String tampered = token.substring(0, token.lastIndexOf('.')) + ".AAAA";
		assertThrows(JwtException.class, () -> jwtService.parse(tampered));
	}

	@Test
	void expiredTokenRejected() {
		JwtService jwtService = new JwtService(SECRET, Duration.ofSeconds(-30));
		String token = jwtService.issue(user(1L, "bob"));
		assertThrows(ExpiredJwtException.class, () -> jwtService.parse(token));
	}

	@Test
	void wrongSecretRejected() {
		String token = new JwtService(SECRET, Duration.ofHours(1)).issue(user(1L, "bob"));
		JwtService other = new JwtService("ffffffffffffffffffffffffffffffffffffffffffffffff", Duration.ofHours(1));
		assertThrows(JwtException.class, () -> other.parse(token));
	}

}
