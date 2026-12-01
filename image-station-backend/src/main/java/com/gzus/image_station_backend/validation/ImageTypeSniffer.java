package com.gzus.image_station_backend.validation;

import java.nio.charset.StandardCharsets;

import com.gzus.image_station_backend.error.ApiException;

/** 按文件头魔数识别 PNG/JPEG/WebP，不信任扩展名与声明的媒体类型。 */
public final class ImageTypeSniffer {

	private ImageTypeSniffer() {
	}

	public static String sniff(byte[] data) {
		if (data == null || data.length == 0) {
			throw ApiException.validationError("上传文件不能为空");
		}
		if (startsWith(data, 0x89, 0x50, 0x4E, 0x47)) {
			return "image/png";
		}
		if (startsWith(data, 0xFF, 0xD8, 0xFF)) {
			return "image/jpeg";
		}
		if (data.length >= 12 && matchesAscii(data, 0, "RIFF") && matchesAscii(data, 8, "WEBP")) {
			return "image/webp";
		}
		throw ApiException.unsupportedMediaType();
	}

	private static boolean startsWith(byte[] data, int... unsignedBytes) {
		if (data.length < unsignedBytes.length) {
			return false;
		}
		for (int i = 0; i < unsignedBytes.length; i++) {
			if ((data[i] & 0xFF) != unsignedBytes[i]) {
				return false;
			}
		}
		return true;
	}

	private static boolean matchesAscii(byte[] data, int offset, String expected) {
		byte[] bytes = expected.getBytes(StandardCharsets.US_ASCII);
		for (int i = 0; i < bytes.length; i++) {
			if (data[offset + i] != bytes[i]) {
				return false;
			}
		}
		return true;
	}

}
