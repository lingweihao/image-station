package com.gzus.image_station_backend.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Set;

import javax.imageio.ImageIO;

import org.springframework.stereotype.Service;

import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.storage.ImageStorage;

import net.coobird.thumbnailator.Thumbnails;

/** 图片内容服务：按白名单宽度即时缩放（不落盘）与原图字节读取、下载文件名规则。 */
@Service
public class ImageContentService {

	private static final Set<Integer> ALLOWED_WIDTHS = Set.of(160, 480, 960);

	private final ImageStorage imageStorage;

	public ImageContentService(ImageStorage imageStorage) {
		this.imageStorage = imageStorage;
	}

	/** 响应字节与对应的 Content-Type。 */
	public record ImageContent(byte[] bytes, String contentType) {
	}

	/**
	 * D2 回落链：width 非白名单（含非数字）→ 原图；解码失败 → 原图；原图宽 ≤ 请求宽 → 原图（不放大）；
	 * 否则 Thumbnailator 缩放为 JPEG。文件缺失由 ImageStorage.read 抛 404。
	 */
	public ImageContent content(long userId, Image image, String rawWidth) {
		byte[] original = imageStorage.read(userId, image.getId(), image.getType());
		Integer width = parseWidth(rawWidth);
		if (width == null) {
			return new ImageContent(original, image.getType());
		}
		try {
			BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(original));
			if (decoded == null || decoded.getWidth() <= width) {
				return new ImageContent(original, image.getType());
			}
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			Thumbnails.of(decoded).width(width).outputFormat("jpg").toOutputStream(out);
			return new ImageContent(out.toByteArray(), "image/jpeg");
		} catch (IOException e) {
			// 坏文件不报 500，回落原图字节
			return new ImageContent(original, image.getType());
		}
	}

	public byte[] originalBytes(long userId, Image image) {
		return imageStorage.read(userId, image.getId(), image.getType());
	}

	/** D4：name 不含 `.` 时按 type 补扩展；已有任意扩展名保持原样。 */
	public String downloadName(Image image) {
		String name = image.getName();
		if (name.contains(".")) {
			return name;
		}
		return name + "." + extensionOf(image.getType());
	}

	private static Integer parseWidth(String rawWidth) {
		if (rawWidth == null || rawWidth.isBlank()) {
			return null;
		}
		try {
			int value = Integer.parseInt(rawWidth.trim());
			return ALLOWED_WIDTHS.contains(value) ? value : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static String extensionOf(String mime) {
		return switch (mime) {
		case "image/png" -> "png";
		case "image/jpeg" -> "jpg";
		case "image/webp" -> "webp";
		default -> throw ApiException.unsupportedMediaType();
		};
	}

}
