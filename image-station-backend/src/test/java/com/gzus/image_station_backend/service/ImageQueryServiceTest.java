package com.gzus.image_station_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.gzus.image_station_backend.dto.ImagePageResponse;
import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.repository.ImageRepository;

/** 分页参数解析、Pageable 换算与信封字段的服务层单测（mock 仓储）。 */
class ImageQueryServiceTest {

	private ImageRepository imageRepository;
	private ImageQueryService service;

	@BeforeEach
	void setUp() {
		imageRepository = mock(ImageRepository.class);
		service = new ImageQueryService(imageRepository);
	}

	private static Image image(long id, Instant uploadTime) {
		Image image = new Image();
		image.setId(id);
		image.setUserId(7L);
		image.setName("n" + id);
		image.setSize(10L);
		image.setType("image/png");
		image.setUploadTime(uploadTime);
		return image;
	}

	private Pageable capturePageable(String page, String size) {
		when(imageRepository.findByUserId(eq(7L), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(), Pageable.ofSize(1), 0));
		service.list(7L, page, size);
		ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
		org.mockito.Mockito.verify(imageRepository).findByUserId(eq(7L), captor.capture());
		return captor.getValue();
	}

	@Test
	void defaultsToPage1Size12() {
		Pageable pageable = capturePageable(null, null);
		assertEquals(0, pageable.getPageNumber());
		assertEquals(12, pageable.getPageSize());
	}

	@Test
	void blankParamsFallBackToDefaults() {
		Pageable pageable = capturePageable("  ", "");
		assertEquals(0, pageable.getPageNumber());
		assertEquals(12, pageable.getPageSize());
	}

	@Test
	void convertsPageToZeroBasedOffset() {
		Pageable pageable = capturePageable("3", "6");
		assertEquals(2, pageable.getPageNumber());
		assertEquals(6, pageable.getPageSize());
	}

	@Test
	void sortIsUploadTimeDescThenIdDesc() {
		Sort sort = capturePageable("1", "10").getSort();
		assertEquals(List.of("uploadTime", "id"), sort.stream().map(Sort.Order::getProperty).toList());
		assertTrue(sort.getOrderFor("uploadTime").getDirection() == Sort.Direction.DESC);
		assertTrue(sort.getOrderFor("id").getDirection() == Sort.Direction.DESC);
	}

	@Test
	void rejectsPageBelowOne() {
		ApiException e = assertThrows(ApiException.class, () -> service.list(7L, "0", "12"));
		assertEquals("VALIDATION_ERROR", e.getCode());
	}

	@Test
	void rejectsSizeOutOfRange() {
		assertEquals("VALIDATION_ERROR",
				assertThrows(ApiException.class, () -> service.list(7L, "1", "51")).getCode());
		assertEquals("VALIDATION_ERROR",
				assertThrows(ApiException.class, () -> service.list(7L, "1", "0")).getCode());
	}

	@Test
	void rejectsNonIntegerParams() {
		assertEquals("VALIDATION_ERROR",
				assertThrows(ApiException.class, () -> service.list(7L, "abc", "12")).getCode());
		assertEquals("VALIDATION_ERROR",
				assertThrows(ApiException.class, () -> service.list(7L, "1", "2.5")).getCode());
	}

	@Test
	void envelopeEchoesRequestedPageAndPageCounts() {
		Pageable pageable = PageRequest.of(0, 12);
		List<Image> rows = List.of(image(2L, Instant.parse("2026-01-02T00:00:00Z")),
				image(1L, Instant.parse("2026-01-01T00:00:00Z")));
		when(imageRepository.findByUserId(eq(7L), any(Pageable.class)))
				.thenReturn(new PageImpl<>(rows, pageable, 20));

		ImagePageResponse response = service.list(7L, "1", "12");
		assertEquals(20, response.totalElements());
		assertEquals(2, response.totalPages());
		assertEquals(1, response.currentPage());
		assertEquals(12, response.size());
		assertEquals(List.of(2L, 1L), response.content().stream().map(r -> r.id()).toList());
	}

	@Test
	void beyondLastPageEchoesRequestedPageWithEmptyContent() {
		Pageable pageable = PageRequest.of(8, 12);
		when(imageRepository.findByUserId(eq(7L), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(), pageable, 5));

		ImagePageResponse response = service.list(7L, "9", "12");
		assertTrue(response.content().isEmpty());
		assertEquals(5, response.totalElements());
		assertEquals(1, response.totalPages());
		assertEquals(9, response.currentPage());
	}

	@Test
	void detailReturnsImageForOwner() {
		Image owned = image(42L, Instant.now());
		when(imageRepository.findByIdAndUserId(42L, 7L)).thenReturn(Optional.of(owned));
		assertEquals(owned, service.detail(42L, 7L));
	}

	@Test
	void detailThrowsImageNotFoundForMissingOrForeign() {
		when(imageRepository.findByIdAndUserId(any(), any())).thenReturn(Optional.empty());
		ApiException e = assertThrows(ApiException.class, () -> service.detail(99L, 7L));
		assertEquals("IMAGE_NOT_FOUND", e.getCode());
	}

}
