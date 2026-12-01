package com.gzus.image_station_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.repository.ImageRepository;
import com.gzus.image_station_backend.storage.ImageStorage;

@ExtendWith(MockitoExtension.class)
class ImageWriteServiceTest {

	@Mock
	private ImageRepository imageRepository;

	@Mock
	private ImageStorage imageStorage;

	private ImageWriteService service;

	@BeforeEach
	void setUp() {
		service = new ImageWriteService(imageRepository, imageStorage);
	}

	private static byte[] jpeg(int extraBytes) {
		byte[] data = new byte[3 + extraBytes];
		data[0] = (byte) 0xFF;
		data[1] = (byte) 0xD8;
		data[2] = (byte) 0xFF;
		return data;
	}

	private static byte[] png() {
		return new byte[] { (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4 };
	}

	private void stubSaveAssignsId(long id) {
		when(imageRepository.save(any(Image.class))).thenAnswer((Answer<Image>) invocation -> {
			Image entity = invocation.getArgument(0);
			entity.setId(id);
			return entity;
		});
	}

	@Test
	void uploadValidJpegPersistsEntityAndBytes() {
		stubSaveAssignsId(7L);
		byte[] bytes = jpeg(100);
		Image result = service.upload(new MockMultipartFile("file", "photo.jpg", null, bytes), "峡湾之上", 42L);

		assertEquals(42L, result.getUserId());
		assertEquals("峡湾之上", result.getName());
		assertEquals((long) bytes.length, result.getSize());
		assertEquals("image/jpeg", result.getType());
		assertNotNull(result.getUploadTime());
		assertEquals(result.getUploadTime(), result.getUploadTime().truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
		verify(imageStorage).save(42L, 7L, "image/jpeg", bytes);
	}

	@Test
	void emptyFileRejectedBeforeAnyWrite() {
		ApiException ex = assertThrows(ApiException.class,
				() -> service.upload(new MockMultipartFile("file", "a.png", null, new byte[0]), null, 1L));
		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
		verify(imageRepository, never()).save(any());
		verify(imageStorage, never()).save(anyLong(), anyLong(), anyString(), any());
	}

	@Test
	void oversizeFileRejectedBeforeAnyWrite() {
		ApiException ex = assertThrows(ApiException.class, () -> service
			.upload(new MockMultipartFile("file", "big.jpg", null, jpeg(5 * 1024 * 1024)), null, 1L));
		assertEquals(413, ex.getStatus().value());
		assertEquals("FILE_TOO_LARGE", ex.getCode());
		verify(imageRepository, never()).save(any());
	}

	@Test
	void fakeExtensionRejectedByMagicNumber() {
		ApiException ex = assertThrows(ApiException.class,
				() -> service.upload(new MockMultipartFile("file", "fake.png", null, "not an image".getBytes()), null, 1L));
		assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getStatus());
		verify(imageRepository, never()).save(any());
	}

	@Test
	void blankNameFallsBackToBasenameOfOriginalFilename() {
		stubSaveAssignsId(9L);
		Image result = service.upload(new MockMultipartFile("file", "C:\\path\\to\\IMG_0236.png", null, png()), "  ", 1L);
		assertEquals("IMG_0236.png", result.getName());
	}

	@Test
	void missingBothNamesRejected() {
		ApiException ex = assertThrows(ApiException.class,
				() -> service.upload(new MockMultipartFile("file", null, null, png()), null, 1L));
		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
		verify(imageRepository, never()).save(any());
	}

	@Test
	void invalidNameRejectedBeforeWrite() {
		ApiException ex = assertThrows(ApiException.class,
				() -> service.upload(new MockMultipartFile("file", "a.png", null, png()), "bad/name", 1L));
		assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
		verify(imageRepository, never()).save(any());
	}

	@Test
	void storageFailurePropagatesForTransactionRollback() {
		stubSaveAssignsId(11L);
		doThrow(new UncheckedIOException(new IOException("disk full"))).when(imageStorage)
				.save(anyLong(), anyLong(), anyString(), any());
		assertThrows(UncheckedIOException.class,
				() -> service.upload(new MockMultipartFile("file", "a.png", null, png()), null, 1L));
	}

	@Test
	void renameUpdatesOnlyName() {
		Instant uploadTime = Instant.parse("2026-10-23T10:00:17.000Z");
		Image existing = new Image();
		existing.setId(5L);
		existing.setUserId(42L);
		existing.setName("旧名.png");
		existing.setSize(1234L);
		existing.setType("image/png");
		existing.setUploadTime(uploadTime);
		when(imageRepository.findByIdAndUserId(5L, 42L)).thenReturn(Optional.of(existing));
		stubSaveAssignsId(5L);

		Image result = service.rename(5L, " 新名称.png ", 42L);
		assertEquals("新名称.png", result.getName());
		assertEquals(1234L, result.getSize());
		assertEquals("image/png", result.getType());
		assertEquals(uploadTime, result.getUploadTime());
	}

	@Test
	void renameOtherUsersImageIsNotFound() {
		when(imageRepository.findByIdAndUserId(5L, 42L)).thenReturn(Optional.empty());
		ApiException ex = assertThrows(ApiException.class, () -> service.rename(5L, "ok.png", 42L));
		assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
		assertEquals("IMAGE_NOT_FOUND", ex.getCode());
	}

	@Test
	void renameWithInvalidNameKeepsOriginal() {
		Image existing = new Image();
		existing.setId(5L);
		existing.setName("原.png");
		when(imageRepository.findByIdAndUserId(eq(5L), anyLong())).thenReturn(Optional.of(existing));
		assertThrows(ApiException.class, () -> service.rename(5L, "x".repeat(81), 42L));
		verify(imageRepository, never()).save(any());
		assertEquals("原.png", existing.getName());
	}

}
