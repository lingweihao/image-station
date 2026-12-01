package com.gzus.image_station_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.repository.ImageRepository;

/** 仓储契约测试：用户隔离、uploadTime/id 倒序分页、findByIdAndUserId 边界。 */
@SpringBootTest
class ImageRepositoryTest {

	private static final long USER_A = 900_001L;
	private static final long USER_B = 900_002L;

	@Autowired
	private ImageRepository imageRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	@AfterEach
	void cleanUp() {
		jdbcTemplate.update("DELETE FROM images WHERE user_id IN (?, ?)", USER_A, USER_B);
	}

	private static final Sort SORT = Sort.by(Sort.Order.desc("uploadTime"), Sort.Order.desc("id"));

	@Test
	void ordersByUploadTimeDescThenIdDesc() {
		Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
		Image oldest = save(USER_A, "oldest.png", now.minusSeconds(60));
		Image first = save(USER_A, "first.png", now);
		Image second = save(USER_A, "second.png", now);

		List<Long> ids = imageRepository.findByUserId(USER_A, PageRequest.of(0, 10, SORT)).getContent().stream()
				.map(Image::getId).toList();
		assertEquals(List.of(second.getId(), first.getId(), oldest.getId()), ids,
				"应按 uploadTime 倒序、同刻按 id 倒序");
	}

	@Test
	void pageReturnsOnlyOwnDataWithTotals() {
		save(USER_A, "mine.png", Instant.now().truncatedTo(ChronoUnit.MILLIS));
		save(USER_B, "theirs.png", Instant.now().truncatedTo(ChronoUnit.MILLIS));

		Page<Image> page = imageRepository.findByUserId(USER_A, PageRequest.of(0, 10, SORT));
		assertEquals(1, page.getTotalElements(), "总数应只计本人图片");
		assertEquals(1, page.getContent().size());
		assertEquals(USER_A, page.getContent().get(0).getUserId());
	}

	@Test
	void findByIdAndUserIdHidesOthersImages() {
		Image theirs = save(USER_B, "theirs.png", Instant.now().truncatedTo(ChronoUnit.MILLIS));
		assertTrue(imageRepository.findByIdAndUserId(theirs.getId(), USER_A).isEmpty(),
				"他人图片应按未找到处理");
		assertTrue(imageRepository.findByIdAndUserId(theirs.getId(), USER_B).isPresent(),
				"本人图片应能查到");
	}

	private Image save(long userId, String name, Instant uploadTime) {
		Image image = new Image();
		image.setUserId(userId);
		image.setName(name);
		image.setSize(1024L);
		image.setType("image/png");
		image.setUploadTime(uploadTime);
		return imageRepository.save(image);
	}

}
