package com.gzus.image_station_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class DatabaseConnectivityTest {

	@Test
	void canConnectAndSelectOne() throws Exception {
		Map<String, String> env = loadDotEnv(Path.of(".env"));
		String host = require(env, "DB_HOST");
		String port = require(env, "DB_PORT");
		String user = require(env, "DB_USER");
		String password = require(env, "DB_PASSWORD");
		String database = require(env, "DB_NAME");

		String url = "jdbc:mysql://" + host + ":" + port + "/" + database
				+ "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=UTF-8";

		System.out.printf("Connecting to %s:%s/%s as %s%n", host, port, database, user);

		try (Connection connection = DriverManager.getConnection(url, user, password)) {
			System.out.printf("Connected: %s %s%n", connection.getMetaData().getDatabaseProductName(),
					connection.getMetaData().getDatabaseProductVersion());

			try (Statement statement = connection.createStatement();
					ResultSet resultSet = statement.executeQuery("SELECT 1")) {
				assertTrue(resultSet.next(), "SELECT 1 returned no rows");
				int result = resultSet.getInt(1);
				System.out.println("SELECT 1 => " + result);
				assertEquals(1, result);
			}
		}
	}

	private static Map<String, String> loadDotEnv(Path path) throws IOException {
		if (!Files.exists(path)) {
			throw new IllegalStateException(".env not found: " + path.toAbsolutePath());
		}

		Map<String, String> values = new HashMap<>();
		List<String> lines = Files.readAllLines(path);
		for (String line : lines) {
			String trimmed = line.trim();
			if (trimmed.isEmpty() || trimmed.startsWith("#")) {
				continue;
			}
			int separator = trimmed.indexOf('=');
			if (separator <= 0) {
				continue;
			}
			String key = trimmed.substring(0, separator).trim();
			String value = trimmed.substring(separator + 1).trim();
			if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
				value = value.substring(1, value.length() - 1);
			}
			values.put(key, value);
		}
		return values;
	}

	private static String require(Map<String, String> env, String key) {
		String value = env.get(key);
		if (value == null || value.isBlank()) {
			throw new IllegalStateException("Missing required key in .env: " + key);
		}
		return value;
	}

}
