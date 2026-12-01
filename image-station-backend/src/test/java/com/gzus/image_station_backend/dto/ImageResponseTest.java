package com.gzus.image_station_backend.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.gzus.image_station_backend.entity.Image;

class ImageResponseTest {

	@Test
	void serializesExactlyFiveFieldsWithIsoUploadTime() throws Exception {
		Image image = new Image();
		image.setId(10L);
		image.setUserId(42L);
		image.setName("峡湾之上.jpg");
		image.setSize(250730L);
		image.setType("image/jpeg");
		image.setUploadTime(Instant.parse("2026-10-23T10:00:17.000Z"));

		ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule())
				.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		JsonNode node = mapper.readTree(mapper.writeValueAsString(ImageResponse.from(image)));

		List<String> fields = new ArrayList<>();
		node.fieldNames().forEachRemaining(fields::add);
		assertEquals(List.of("id", "name", "size", "type", "uploadTime"), fields.stream().sorted().toList(),
				"字段集合应恰为五个契约字段");
		assertFalse(fields.contains("userId"), "不应暴露归属用户");
		assertFalse(fields.contains("path"), "不应暴露存储路径");
		assertTrue(node.get("uploadTime").asText().matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,3})?Z"),
				"时间应为 UTC ISO 8601，实际: " + node.get("uploadTime").asText());
		assertEquals("峡湾之上.jpg", node.get("name").asText());
		assertEquals(250730, node.get("size").asInt());
	}

}
