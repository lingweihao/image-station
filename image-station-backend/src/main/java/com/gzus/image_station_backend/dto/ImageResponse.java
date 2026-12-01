package com.gzus.image_station_backend.dto;

import java.time.Instant;

import com.gzus.image_station_backend.entity.Image;

/** 图片对外统一形状；不暴露 userId 与存储路径。 */
public record ImageResponse(Long id, String name, Long size, String type, Instant uploadTime) {

	public static ImageResponse from(Image image) {
		return new ImageResponse(image.getId(), image.getName(), image.getSize(), image.getType(),
				image.getUploadTime());
	}

}
