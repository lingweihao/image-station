package com.gzus.image_station_backend.service;

import java.util.function.Predicate;

/** 邮箱注册时的用户名派生：前缀过滤、截断 24、空回退 user、冲突追加 2/3…（纯函数，便于单测）。 */
public final class UsernameGenerator {

	private static final int BASE_MAX_LENGTH = 24;
	private static final int TOTAL_MAX_LENGTH = 32;
	private static final String FALLBACK = "user";

	private UsernameGenerator() {
	}

	public static String fromEmail(String email, Predicate<String> usernameTaken) {
		String localPart = email.substring(0, email.indexOf('@'));
		String base = localPart.replaceAll("[^a-zA-Z0-9._-]", "").toLowerCase();
		if (base.length() > BASE_MAX_LENGTH) {
			base = base.substring(0, BASE_MAX_LENGTH);
		}
		if (base.isEmpty()) {
			base = FALLBACK;
		}
		if (!usernameTaken.test(base)) {
			return base;
		}
		for (int i = 2;; i++) {
			String suffix = String.valueOf(i);
			int maxBase = TOTAL_MAX_LENGTH - suffix.length();
			String candidate = (base.length() > maxBase ? base.substring(0, maxBase) : base) + suffix;
			if (!usernameTaken.test(candidate)) {
				return candidate;
			}
		}
	}

}
