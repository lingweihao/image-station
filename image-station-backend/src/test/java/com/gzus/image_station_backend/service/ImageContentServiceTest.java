package com.gzus.image_station_backend.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.storage.ImageStorage;

/** 缩放回落链、下载文件名规则的服务层单测（mock 存储）。 */
class ImageContentServiceTest {

	private static final long USER_ID = 7L;

	private ImageStorage imageStorage;
	private ImageContentService service;

	@BeforeEach
	void setUp() {
		imageStorage = mock(ImageStorage.class);
		service = new ImageContentService(imageStorage);
	}

	private static Image image(long id, String name, String type) {
		Image image = new Image();
		image.setId(id);
		image.setUserId(USER_ID);
		image.setName(name);
		image.setSize(4096L);
		image.setType(type);
		image.setUploadTime(Instant.parse("2026-01-01T00:00:00Z"));
		return image;
	}

	private static byte[] jpeg(int width, int height) throws Exception {
		BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.fillRect(0, 0, width / 2, height);
		g.dispose();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		return out.toByteArray();
	}

	private static byte[] png(int width, int height) throws Exception {
		BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.fillRect(width / 2, 0, width / 2, height);
		g.dispose();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	private void stubStorage(Image image, byte[] bytes) {
		when(imageStorage.read(USER_ID, image.getId(), image.getType())).thenReturn(bytes);
	}

	@Test
	void noWidthReturnsOriginalBytesWithStoredMime() throws Exception {
		Image image = image(1L, "a.jpg", "image/jpeg");
		byte[] original = jpeg(960, 640);
		stubStorage(image, original);

		ImageContentService.ImageContent content = service.content(USER_ID, image, null);
		assertArrayEquals(original, content.bytes());
		assertEquals("image/jpeg", content.contentType());
	}

	@Test
	void whitelistedWidthScalesToJpegPreservingAspect() throws Exception {
		Image image = image(2L, "b.jpg", "image/jpeg");
		stubStorage(image, jpeg(960, 640));

		ImageContentService.ImageContent content = service.content(USER_ID, image, "160");
		assertEquals("image/jpeg", content.contentType());
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(content.bytes()));
		assertNotNull(decoded, "变体应为可解码图片");
		assertEquals(160, decoded.getWidth());
		assertTrue(Math.abs(decoded.getHeight() - 107) <= 1, "宽高比应保持一致，实际高: " + decoded.getHeight());
	}

	@Test
	void nonWhitelistAndNonNumericWidthFallBackToOriginal() throws Exception {
		Image image = image(3L, "c.jpg", "image/jpeg");
		byte[] original = jpeg(960, 640);
		stubStorage(image, original);

		for (String width : new String[] { "abc", "320", "0", "9600", " 160x ", "" }) {
			ImageContentService.ImageContent content = service.content(USER_ID, image, width);
			assertArrayEquals(original, content.bytes(), "width=" + width + " 应回落原图");
			assertEquals("image/jpeg", content.contentType());
		}
	}

	@Test
	void smallImageIsNotUpscaled() throws Exception {
		Image image = image(4L, "d.png", "image/png");
		byte[] original = png(160, 160);
		stubStorage(image, original);

		ImageContentService.ImageContent content = service.content(USER_ID, image, "480");
		assertArrayEquals(original, content.bytes(), "原图宽不大于请求宽时应返回原图（不放大）");
		assertEquals("image/png", content.contentType());
	}

	@Test
	void webpSampleScalesToValidJpeg() throws Exception {
		Path sample = Path.of("..", "prototype", "gallery", "photo-0-960.webp").normalize();
		assertTrue(Files.isRegularFile(sample), "WebP 样本应存在: " + sample.toAbsolutePath());
		Image image = image(5L, "e.webp", "image/webp");
		stubStorage(image, Files.readAllBytes(sample));

		ImageContentService.ImageContent content = service.content(USER_ID, image, "480");
		assertEquals("image/jpeg", content.contentType());
		assertEquals(0xFF, content.bytes()[0] & 0xFF, "应为 JPEG 魔数");
		assertEquals(0xD8, content.bytes()[1] & 0xFF);
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(content.bytes()));
		assertNotNull(decoded, "缩放结果应为合法 JPEG");
		assertEquals(480, decoded.getWidth());
	}

	@Test
	void corruptBytesFallBackToOriginalWithoutError() throws Exception {
		Image image = image(6L, "f.png", "image/png");
		byte[] original = { 1, 2, 3, 4, 5 };
		stubStorage(image, original);

		ImageContentService.ImageContent content = service.content(USER_ID, image, "160");
		assertArrayEquals(original, content.bytes(), "解码失败应回落原图而非报错");
	}

	@Test
	void scalingNeverWritesStorage() throws Exception {
		Image image = image(7L, "g.jpg", "image/jpeg");
		stubStorage(image, jpeg(960, 640));
		service.content(USER_ID, image, "160");
		verify(imageStorage, never()).save(anyLong(), anyLong(), anyString(), any());
	}

	@Test
	void downloadNameAppendsExtensionByMime() {
		assertEquals("峡湾之上.jpg", service.downloadName(image(8L, "峡湾之上", "image/jpeg")));
		assertEquals("photo.png", service.downloadName(image(9L, "photo", "image/png")));
		assertEquals("anim.webp", service.downloadName(image(10L, "anim", "image/webp")));
	}

	@Test
	void downloadNameKeepsExistingExtension() {
		assertEquals("IMG_0236.png", service.downloadName(image(11L, "IMG_0236.png", "image/jpeg")));
		assertEquals("weird.tar", service.downloadName(image(12L, "weird.tar", "image/png")));
	}

}
