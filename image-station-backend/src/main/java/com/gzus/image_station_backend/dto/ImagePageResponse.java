package com.gzus.image_station_backend.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/** 分页信封；currentPage 回显请求页码，超页时仍为请求值。 */
public record ImagePageResponse(List<ImageResponse> content, long totalElements, int totalPages, int currentPage,
		int size) {

	public static ImagePageResponse of(Page<com.gzus.image_station_backend.entity.Image> page, int requestedPage,
			int requestedSize) {
		List<ImageResponse> content = page.getContent().stream().map(ImageResponse::from).toList();
		return new ImagePageResponse(content, page.getTotalElements(), page.getTotalPages(), requestedPage,
				requestedSize);
	}

}
