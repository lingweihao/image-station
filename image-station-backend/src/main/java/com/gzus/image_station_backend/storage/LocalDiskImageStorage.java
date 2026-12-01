package com.gzus.image_station_backend.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.stereotype.Component;

import com.gzus.image_station_backend.error.ApiException;

/** 本地磁盘实现：{storageRoot}/{userId}/{id}.{ext}，按用户目录隔离。 */
@Component
public class LocalDiskImageStorage implements ImageStorage {

	private final Path root;

	public LocalDiskImageStorage(StorageProperties properties) {
		this.root = Path.of(properties.getRoot());
	}

	@Override
	public void save(long userId, long imageId, String mime, byte[] content) {
		Path target = pathFor(userId, imageId, mime);
		try {
			Files.createDirectories(target.getParent());
			Files.write(target, content);
		} catch (IOException e) {
			throw new UncheckedIOException("保存图片文件失败", e);
		}
	}

	@Override
	public byte[] read(long userId, long imageId, String mime) {
		Path target = pathFor(userId, imageId, mime);
		if (!Files.isRegularFile(target)) {
			throw ApiException.imageNotFound();
		}
		try {
			return Files.readAllBytes(target);
		} catch (IOException e) {
			throw new UncheckedIOException("读取图片文件失败", e);
		}
	}

	private Path pathFor(long userId, long imageId, String mime) {
		return root.resolve(String.valueOf(userId)).resolve(imageId + "." + extensionOf(mime));
	}

	static String extensionOf(String mime) {
		return switch (mime) {
		case "image/png" -> "png";
		case "image/jpeg" -> "jpg";
		case "image/webp" -> "webp";
		default -> throw ApiException.unsupportedMediaType();
		};
	}

}
