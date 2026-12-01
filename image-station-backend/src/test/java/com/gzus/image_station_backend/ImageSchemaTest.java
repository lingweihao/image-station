package com.gzus.image_station_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** 核对 Hibernate 自动创建的 images 表结构与复合索引，且 users 表未受影响。 */
@SpringBootTest
class ImageSchemaTest {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void imagesTableCreatedByHibernate() {
		List<String> columns = jdbcTemplate.queryForList(
				"SELECT column_name FROM information_schema.columns"
						+ " WHERE table_schema = DATABASE() AND table_name = 'images'",
				String.class);
		assertTrue(columns.containsAll(List.of("id", "user_id", "name", "size", "type", "upload_time")),
				"images 表应含全部设计列，实际: " + columns);
	}

	@Test
	void compositeIndexMatchesDesign() {
		List<String> indexedColumns = jdbcTemplate.queryForList(
				"SELECT column_name FROM information_schema.statistics"
						+ " WHERE table_schema = DATABASE() AND table_name = 'images'"
						+ " AND index_name = 'idx_images_user_upload' ORDER BY seq_in_index",
				String.class);
		assertEquals(List.of("user_id", "upload_time", "id"), indexedColumns);
	}

	@Test
	void usersTableStillExists() {
		Integer count = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM information_schema.tables"
						+ " WHERE table_schema = DATABASE() AND table_name = 'users'",
				Integer.class);
		assertEquals(1, count, "既有 users 表不应受影响");
	}

}
