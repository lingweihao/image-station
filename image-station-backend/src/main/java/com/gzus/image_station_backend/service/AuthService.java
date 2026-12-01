package com.gzus.image_station_backend.service;

import java.time.Instant;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.gzus.image_station_backend.entity.User;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.repository.UserRepository;

@Service
public class AuthService {

	private static final String EMAIL_PATTERN = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	public User register(String rawIdentifier, String password) {
		String identifier = normalize(rawIdentifier);
		validatePassword(password);

		User user = new User();
		user.setCreatedAt(Instant.now());
		user.setPasswordHash(passwordEncoder.encode(password));

		boolean emailRegister = identifier.contains("@");
		if (emailRegister) {
			validateEmail(identifier);
			if (userRepository.existsByEmail(identifier)) {
				throw ApiException.emailExists();
			}
			user.setEmail(identifier);
			user.setUsername(UsernameGenerator.fromEmail(identifier, userRepository::existsByUsername));
		} else {
			validateUsername(identifier);
			if (userRepository.existsByUsername(identifier)) {
				throw ApiException.usernameExists();
			}
			user.setUsername(identifier);
			user.setEmail(null);
		}

		try {
			return userRepository.save(user);
		} catch (DataIntegrityViolationException ex) {
			// 并发兜底：唯一索引冲突映射回对应 409
			throw emailRegister ? ApiException.emailExists() : ApiException.usernameExists();
		}
	}

	public User login(String rawIdentifier, String password) {
		String identifier = normalize(rawIdentifier);
		if (password == null || password.isEmpty()) {
			throw ApiException.invalidCredentials();
		}
		User user = (identifier.contains("@")
				? userRepository.findByEmail(identifier)
				: userRepository.findByUsername(identifier))
						.orElseThrow(ApiException::invalidCredentials);
		if (!passwordEncoder.matches(password, user.getPasswordHash())) {
			throw ApiException.invalidCredentials();
		}
		return user;
	}

	public User profile(long userId) {
		return userRepository.findById(userId).orElseThrow(ApiException::unauthorized);
	}

	private static String normalize(String identifier) {
		if (identifier == null || identifier.trim().isEmpty()) {
			throw ApiException.validationError("用户名/邮箱不能为空");
		}
		return identifier.trim().toLowerCase();
	}

	private static void validatePassword(String password) {
		if (password == null || password.length() < 6 || password.length() > 64) {
			throw ApiException.validationError("密码须为6—64个字符");
		}
	}

	private static void validateUsername(String username) {
		if (username.length() < 2 || username.length() > 32 || username.chars().anyMatch(Character::isWhitespace)) {
			throw ApiException.validationError("用户名须为2—32个字符，不能包含空白");
		}
	}

	private static void validateEmail(String email) {
		if (email.length() > 254 || !email.matches(EMAIL_PATTERN)) {
			throw ApiException.validationError("邮箱格式不正确或长度超过254字符");
		}
	}

}
