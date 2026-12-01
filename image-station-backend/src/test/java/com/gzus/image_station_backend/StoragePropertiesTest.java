package com.gzus.image_station_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.gzus.image_station_backend.storage.StorageProperties;

@SpringBootTest
class StoragePropertiesTest {

	@Autowired
	private StorageProperties storageProperties;

	@Test
	void storageRootIsInjected() {
		assertEquals("./data/storage", storageProperties.getRoot());
	}

}
