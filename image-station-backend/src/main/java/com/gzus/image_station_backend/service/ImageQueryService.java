package com.gzus.image_station_backend.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.gzus.image_station_backend.dto.ImagePageResponse;
import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.repository.ImageRepository;

/** 图片只读查询：分页列表与详情。参数校验在本服务内完成，不依赖全局异常处理器的类型转换映射。 */
@Service
public class ImageQueryService {

	private static final int DEFAULT_PAGE = 1;
	private static final int DEFAULT_SIZE = 12;
	private static final int MAX_SIZE = 50;

	private final ImageRepository imageRepository;

	public ImageQueryService(ImageRepository imageRepository) {
		this.imageRepository = imageRepository;
	}

	public ImagePageResponse list(Long userId, String rawPage, String rawSize) {
		int page = parsePage(rawPage == null || rawPage.isBlank() ? String.valueOf(DEFAULT_PAGE) : rawPage);
		int size = parseSize(rawSize == null || rawSize.isBlank() ? String.valueOf(DEFAULT_SIZE) : rawSize);
		PageRequest pageable = PageRequest.of(page - 1, size,
				Sort.by(Sort.Direction.DESC, "uploadTime", "id"));
		Page<Image> result = imageRepository.findByUserId(userId, pageable);
		return ImagePageResponse.of(result, page, size);
	}

	public Image detail(Long id, Long userId) {
		return imageRepository.findByIdAndUserId(id, userId).orElseThrow(ApiException::imageNotFound);
	}

	private static int parsePage(String raw) {
		int value;
		try {
			value = Integer.parseInt(raw);
		} catch (NumberFormatException e) {
			throw invalid();
		}
		if (value < 1) {
			throw invalid();
		}
		return value;
	}

	private static int parseSize(String raw) {
		int value;
		try {
			value = Integer.parseInt(raw);
		} catch (NumberFormatException e) {
			throw invalid();
		}
		if (value < 1 || value > MAX_SIZE) {
			throw invalid();
		}
		return value;
	}

	private static ApiException invalid() {
		return ApiException.validationError("分页参数不合法：page 为不小于1的整数，size 为1—50的整数");
	}

}
