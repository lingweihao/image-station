package com.gzus.image_station_backend.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ApiExceptionImageFactoryTest {

	@Test
	void imageNotFound() {
		ApiException ex = ApiException.imageNotFound();
		assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
		assertEquals("IMAGE_NOT_FOUND", ex.getCode());
		assertTrue(ex.getMessage().contains("图片"));
	}

	@Test
	void fileTooLarge() {
		ApiException ex = ApiException.fileTooLarge();
		assertEquals(413, ex.getStatus().value());
		assertEquals("FILE_TOO_LARGE", ex.getCode());
		assertTrue(ex.getMessage().contains("5MiB"));
	}

	@Test
	void unsupportedMediaType() {
		ApiException ex = ApiException.unsupportedMediaType();
		assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getStatus());
		assertEquals("UNSUPPORTED_MEDIA_TYPE", ex.getCode());
		assertTrue(ex.getMessage().contains("PNG"));
	}

}
