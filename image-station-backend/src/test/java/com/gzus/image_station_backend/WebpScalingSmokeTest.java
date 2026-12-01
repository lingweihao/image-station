package com.gzus.image_station_backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import net.coobird.thumbnailator.Thumbnails;

/** 冒烟测试：imageio-webp 能解码 WebP，Thumbnailator 能缩放为 JPEG（供后续预览接口使用）。 */
class WebpScalingSmokeTest {

	@Test
	void webpDecodesAndScalesToJpeg() throws Exception {
		Path file = Path.of("..", "prototype", "gallery", "photo-0-160.webp").normalize();
		assertTrue(Files.isRegularFile(file), "样例图片应存在: " + file.toAbsolutePath());

		BufferedImage image = ImageIO.read(file.toFile());
		assertNotNull(image, "imageio-webp 应将 WebP 解码为 BufferedImage");
		assertTrue(image.getWidth() > 0 && image.getHeight() > 0);

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Thumbnails.of(image).size(80, 80).outputFormat("jpg").toOutputStream(out);
		byte[] jpeg = out.toByteArray();
		assertTrue(jpeg.length > 0, "缩放结果应非空");
		assertEquals(0xFF, jpeg[0] & 0xFF, "应为 JPEG 魔数 FF D8");
		assertEquals(0xD8, jpeg[1] & 0xFF);
	}

}
