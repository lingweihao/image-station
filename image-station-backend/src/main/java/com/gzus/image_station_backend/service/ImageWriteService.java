package com.gzus.image_station_backend.service;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.repository.ImageRepository;
import com.gzus.image_station_backend.storage.ImageStorage;
import com.gzus.image_station_backend.validation.ImageNameValidator;
import com.gzus.image_station_backend.validation.ImageTypeSniffer;

/** 图片写入：上传（校验链→落库→落盘）与更名（仅动 name）。 */
@Service
public class ImageWriteService {

	private static final long MAX_BYTES = 5L * 1024 * 1024;

	private final ImageRepository imageRepository;
	private final ImageStorage imageStorage;

	public ImageWriteService(ImageRepository imageRepository, ImageStorage imageStorage) {
		this.imageRepository = imageRepository;
		this.imageStorage = imageStorage;
	}

	@Transactional
	public Image upload(MultipartFile file, String rawName, long userId) {
		if (file == null || file.isEmpty()) {
			throw ApiException.validationError("上传文件不能为空");
		}
		byte[] bytes;
		try {
			bytes = file.getBytes();
		} catch (IOException e) {
			throw ApiException.validationError("读取上传文件失败");
		}
		String mime = ImageTypeSniffer.sniff(bytes);
		if (bytes.length > MAX_BYTES) {
			throw ApiException.fileTooLarge();
		}
		String name = ImageNameValidator.validate(resolveName(rawName, file.getOriginalFilename()));

		Image image = new Image();
		image.setUserId(userId);
		image.setName(name);
		image.setSize((long) bytes.length);
		image.setType(mime);
		image.setUploadTime(Instant.now().truncatedTo(ChronoUnit.MILLIS));
		imageRepository.save(image);
		imageStorage.save(userId, image.getId(), mime, bytes);
		return image;
	}

	@Transactional
	public Image rename(long imageId, String rawName, long userId) {
		Image image = imageRepository.findByIdAndUserId(imageId, userId).orElseThrow(ApiException::imageNotFound);
		String name = ImageNameValidator.validate(rawName);
		image.setName(name);
		return imageRepository.save(image);
	}

	/** name 留空时取原始文件名的文件部分（截去路径）。 */
	static String resolveName(String rawName, String originalFilename) {
		if (rawName != null && !rawName.isBlank()) {
			return rawName;
		}
		if (originalFilename == null || originalFilename.isBlank()) {
			throw ApiException.validationError("图片名称不能为空：请提供名称或带文件名的上传");
		}
		int slash = Math.max(originalFilename.lastIndexOf('/'), originalFilename.lastIndexOf('\\'));
		return originalFilename.substring(slash + 1);
	}

}
