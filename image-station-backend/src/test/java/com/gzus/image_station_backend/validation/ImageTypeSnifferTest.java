package com.gzus.image_station_backend.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.gzus.image_station_backend.error.ApiException;

class ImageTypeSnifferTest {

	@Test
	void detectsPng() {
		assertEquals("image/png", ImageTypeSniffer
				.sniff(new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A }));
	}

	@Test
	void detectsJpeg() {
		assertEquals("image/jpeg", ImageTypeSniffer.sniff(new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0 }));
	}

	@Test
	void detectsWebp() {
		byte[] data = new byte[16];
		System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, data, 0, 4);
		System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, data, 8, 4);
		assertEquals("image/webp", ImageTypeSniffer.sniff(data));
	}

	@Test
	void rejectsFakeExtension() {
		ApiException ex = assertThrows(ApiException.class,
				() -> ImageTypeSniffer.sniff("this is not an image, but named .png".getBytes(StandardCharsets.UTF_8)));
		assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getStatus());
		assertEquals("UNSUPPORTED_MEDIA_TYPE", ex.getCode());
	}

	@Test
	void rejectsEmptyFileWithValidationError() {
		ApiException ex = assertThrows(ApiException.class, () -> ImageTypeSniffer.sniff(new byte[0]));
		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
		assertEquals("VALIDATION_ERROR", ex.getCode());

		assertThrows(ApiException.class, () -> ImageTypeSniffer.sniff(null));
	}

	@Test
	void rejectsTooShortBytes() {
		ApiException ex = assertThrows(ApiException.class, () -> ImageTypeSniffer.sniff(new byte[] { (byte) 0x89, 0x50 }));
		assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getStatus());
	}

}
