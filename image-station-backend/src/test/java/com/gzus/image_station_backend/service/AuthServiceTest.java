package com.gzus.image_station_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.gzus.image_station_backend.entity.User;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.repository.UserRepository;

class AuthServiceTest {

	private UserRepository userRepository;
	private PasswordEncoder passwordEncoder;
	private AuthService authService;

	@BeforeEach
	void setUp() {
		userRepository = mock(UserRepository.class);
		passwordEncoder = new BCryptPasswordEncoder();
		authService = new AuthService(userRepository, passwordEncoder);
		when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
	}

	private static String codeOf(Runnable action) {
		ApiException ex = assertThrows(ApiException.class, action::run);
		return ex.getCode();
	}

	@Test
	void registerWithUsernameStoresLowercaseAndHash() {
		when(userRepository.existsByUsername("alice")).thenReturn(false);

		authService.register(" Alice ", "secret123");

		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		org.mockito.Mockito.verify(userRepository).save(captor.capture());
		User saved = captor.getValue();
		assertEquals("alice", saved.getUsername());
		assertNull(saved.getEmail());
		assertFalse("secret123".equals(saved.getPasswordHash()));
		assertTrue(passwordEncoder.matches("secret123", saved.getPasswordHash()));
	}

	@Test
	void registerWithEmailDerivesUsername() {
		when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
		when(userRepository.existsByUsername("alice")).thenReturn(true);
		when(userRepository.existsByUsername("alice2")).thenReturn(false);

		authService.register("Alice@Example.COM", "secret123");

		ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
		org.mockito.Mockito.verify(userRepository).save(captor.capture());
		assertEquals("alice2", captor.getValue().getUsername());
		assertEquals("alice@example.com", captor.getValue().getEmail());
	}

	@Test
	void registerRejectsInvalidParameters() {
		assertEquals("VALIDATION_ERROR", codeOf(() -> authService.register("bob", "12345")));
		assertEquals("VALIDATION_ERROR", codeOf(() -> authService.register("b ob", "secret123")));
		assertEquals("VALIDATION_ERROR", codeOf(() -> authService.register("a", "secret123")));
		assertEquals("VALIDATION_ERROR", codeOf(() -> authService.register("not-an-email@", "secret123")));
		assertEquals("VALIDATION_ERROR", codeOf(() -> authService.register("  ", "secret123")));
	}

	@Test
	void registerMapsDuplicatesTo409() {
		when(userRepository.existsByUsername("alice")).thenReturn(true);
		assertEquals("USERNAME_EXISTS", codeOf(() -> authService.register("alice", "secret123")));

		when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);
		assertEquals("EMAIL_EXISTS", codeOf(() -> authService.register("alice@example.com", "secret123")));
	}

	@Test
	void registerFallsBackTo409OnUniqueIndexViolation() {
		when(userRepository.existsByUsername(anyString())).thenReturn(false);
		when(userRepository.save(any(User.class))).thenThrow(new DataIntegrityViolationException("dup"));

		assertEquals("USERNAME_EXISTS", codeOf(() -> authService.register("racer", "secret123")));
	}

	@Test
	void loginByEmailAndUsername() {
		User stored = storedUser("alice", "alice@example.com", "secret123");

		when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(stored));
		assertEquals(stored, authService.login("ALICE@example.com", "secret123"));

		when(userRepository.findByUsername("alice")).thenReturn(Optional.of(stored));
		assertEquals(stored, authService.login("Alice", "secret123"));
	}

	@Test
	void loginFailureIsIndistinguishable() {
		when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());
		assertEquals("INVALID_CREDENTIALS", codeOf(() -> authService.login("ghost", "secret123")));

		User stored = storedUser("alice", null, "secret123");
		when(userRepository.findByUsername("alice")).thenReturn(Optional.of(stored));
		assertEquals("INVALID_CREDENTIALS", codeOf(() -> authService.login("alice", "wrong-pass")));
	}

	private User storedUser(String username, String email, String rawPassword) {
		User user = new User();
		user.setId(1L);
		user.setUsername(username);
		user.setEmail(email);
		user.setPasswordHash(passwordEncoder.encode(rawPassword));
		return user;
	}

}
