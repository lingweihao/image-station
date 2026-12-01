package com.gzus.image_station_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class UsernameGeneratorTest {

	@Test
	void prefixNotTaken() {
		Set<String> taken = new HashSet<>();
		assertEquals("alice", UsernameGenerator.fromEmail("alice@example.com", taken::contains));
	}

	@Test
	void appendsNumberOnConflict() {
		Set<String> taken = new HashSet<>(Set.of("alice", "alice2"));
		assertEquals("alice3", UsernameGenerator.fromEmail("alice@example.com", taken::contains));
	}

	@Test
	void filtersIllegalChars() {
		Set<String> taken = new HashSet<>();
		assertEquals("a.b_c-d", UsernameGenerator.fromEmail("a.b_c-d*!?@example.com", taken::contains));
	}

	@Test
	void truncatesTo24() {
		Set<String> taken = new HashSet<>();
		String local = "a".repeat(40);
		String result = UsernameGenerator.fromEmail(local + "@example.com", taken::contains);
		assertEquals(24, result.length());
		assertEquals("a".repeat(24), result);
	}

	@Test
	void emptyPrefixFallsBackToUser() {
		Set<String> taken = new HashSet<>();
		assertEquals("user", UsernameGenerator.fromEmail("***@example.com", taken::contains));
	}

	@Test
	void keepsWithin32WhenAppending() {
		Set<String> taken = new HashSet<>();
		String base = "b".repeat(24);
		taken.add(base);
		taken.add(base + "2");
		String result = UsernameGenerator.fromEmail(base + "@example.com", taken::contains);
		assertEquals(base + "3", result);
	}

}
