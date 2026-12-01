package com.gzus.image_station_backend.web;

import java.time.Instant;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.gzus.image_station_backend.entity.User;
import com.gzus.image_station_backend.service.AuthService;
import com.gzus.image_station_backend.service.JwtService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final AuthService authService;
	private final JwtService jwtService;

	public AuthController(AuthService authService, JwtService jwtService) {
		this.authService = authService;
		this.jwtService = jwtService;
	}

	public record RegisterRequest(@NotBlank(message = "用户名/邮箱不能为空") String identifier,
			@NotBlank(message = "密码不能为空") String password) {
	}

	public record LoginRequest(@NotBlank(message = "用户名/邮箱不能为空") String identifier,
			@NotBlank(message = "密码不能为空") String password) {
	}

	public record UserResponse(Long id, String username, String email, Instant createdAt) {
		static UserResponse from(User user) {
			return new UserResponse(user.getId(), user.getUsername(),
					user.getEmail() == null ? "" : user.getEmail(), user.getCreatedAt());
		}
	}

	public record LoginResponse(UserResponse user, String token) {
	}

	@PostMapping("/register")
	public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
		User user = authService.register(request.identifier(), request.password());
		return ResponseEntity.status(201).body(UserResponse.from(user));
	}

	@PostMapping("/login")
	public LoginResponse login(@Valid @RequestBody LoginRequest request) {
		User user = authService.login(request.identifier(), request.password());
		return new LoginResponse(UserResponse.from(user), jwtService.issue(user));
	}

	@PostMapping("/logout")
	public ResponseEntity<Void> logout() {
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/profile")
	public UserResponse profile(@AuthenticationPrincipal JwtService.AuthPrincipal principal) {
		return UserResponse.from(authService.profile(principal.id()));
	}

}
