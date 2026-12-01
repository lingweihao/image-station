package com.gzus.image_station_backend.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.gzus.image_station_backend.error.ApiException;

class ImageNameValidatorTest {

	@Test
	void validNamePasses() {
		assertEquals("峡湾之上.jpg", ImageNameValidator.validate("峡湾之上.jpg"));
	}

	@Test
	void trimsSurroundingWhitespace() {
		assertEquals("photo.png", ImageNameValidator.validate("  photo.png "));
	}

	@Test
	void rejectsSlash() {
		assertValidationError("a/b.png");
		assertValidationError("a\\b.png");
	}

	@Test
	void rejectsTooLong() {
		assertValidationError("n".repeat(81));
	}

	@Test
	void rejectsBlank() {
		assertValidationError("   ");
		assertValidationError("");
		assertValidationError(null);
	}

	@Test
	void rejectsControlCharacters() {
		assertValidationError("bad\u0001name.png");
		assertValidationError("bad\u007fname.png");
	}

	@Test
	void boundaryLengthsAccepted() {
		assertEquals("n", ImageNameValidator.validate("n"));
		assertEquals("n".repeat(80), ImageNameValidator.validate("n".repeat(80)));
	}

	private void assertValidationError(String raw) {
		ApiException ex = assertThrows(ApiException.class, () -> ImageNameValidator.validate(raw));
		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
		assertEquals("VALIDATION_ERROR", ex.getCode());
	}

}
