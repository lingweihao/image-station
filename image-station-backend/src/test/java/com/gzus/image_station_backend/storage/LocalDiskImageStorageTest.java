package com.gzus.image_station_backend.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

import com.gzus.image_station_backend.error.ApiException;

class LocalDiskImageStorageTest {

	@TempDir
	Path tempDir;

	private LocalDiskImageStorage storage() {
		StorageProperties properties = new StorageProperties();
		properties.setRoot(tempDir.toString());
		return new LocalDiskImageStorage(properties);
	}

	@Test
	void saveThenReadReturnsIdenticalBytes() {
		byte[] png = new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 1, 2, 3 };
		storage().save(7L, 42L, "image/png", png);
		assertTrue(Files.exists(tempDir.resolve("7").resolve("42.png")), "应按 {userId}/{id}.{ext} 落盘");
		assertArrayEquals(png, storage().read(7L, 42L, "image/png"));
	}

	@Test
	void extensionMappingPerMime() {
		storage().save(1L, 100L, "image/jpeg", new byte[] { 1 });
		storage().save(1L, 101L, "image/webp", new byte[] { 2 });
		assertTrue(Files.exists(tempDir.resolve("1").resolve("100.jpg")));
		assertTrue(Files.exists(tempDir.resolve("1").resolve("101.webp")));
	}

	@Test
	void differentUsersAreIsolated() {
		storage().save(1L, 9L, "image/png", new byte[] { 1, 1 });
		storage().save(2L, 9L, "image/png", new byte[] { 2, 2 });
		assertTrue(Files.exists(tempDir.resolve("1").resolve("9.png")));
		assertTrue(Files.exists(tempDir.resolve("2").resolve("9.png")));
		assertArrayEquals(new byte[] { 2, 2 }, storage().read(2L, 9L, "image/png"));
	}

	@Test
	void readMissingFileThrowsImageNotFound() {
		ApiException ex = assertThrows(ApiException.class, () -> storage().read(7L, 999L, "image/png"));
		assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
		assertEquals("IMAGE_NOT_FOUND", ex.getCode());
	}

	@Test
	void unknownMimeRejected() {
		ApiException ex = assertThrows(ApiException.class,
				() -> storage().save(1L, 1L, "image/gif", new byte[] { 1 }));
		assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getStatus());
	}

}
