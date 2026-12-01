package com.gzus.image_station_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.gzus.image_station_backend.entity.User;
import com.gzus.image_station_backend.repository.UserRepository;

/** 依赖本地 MySQL（.env 配置），核对 users 表建表与唯一约束行为。 */
@SpringBootTest
class UserPersistenceTest {

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@AfterEach
	void cleanup() {
		userRepository.findByUsername("persist_a").ifPresent(userRepository::delete);
		userRepository.findByUsername("persist_b").ifPresent(userRepository::delete);
		userRepository.findByUsername("persist_c").ifPresent(userRepository::delete);
	}

	@Test
	void usersTableCreatedByHibernate() {
		Integer count = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'users'",
				Integer.class);
		assertEquals(1, count, "Hibernate 应已自动创建 users 表");
	}

	@Test
	void twoUsersWithNullEmailCoexist() {
		User a = userRepository.save(newUser("persist_a", null));
		User b = userRepository.save(newUser("persist_b", null));
		assertTrue(a.getId() != null && b.getId() != null);
		assertEquals(2, userRepository.findAll().stream()
				.filter(u -> u.getEmail() == null && u.getUsername().startsWith("persist_")).count());
	}

	@Test
	void duplicateEmailRejectedByUniqueIndex() {
		userRepository.save(newUser("persist_a", "persist@example.test"));
		assertThrows(DataIntegrityViolationException.class,
				() -> userRepository.save(newUser("persist_b", "persist@example.test")));
	}

	private static User newUser(String username, String email) {
		User user = new User();
		user.setUsername(username);
		user.setEmail(email);
		user.setPasswordHash("$2a$10$0000000000000000000000000000000000000000000000000000");
		user.setCreatedAt(Instant.now());
		return user;
	}

}
