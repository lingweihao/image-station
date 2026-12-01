package com.gzus.image_station_backend.validation;

import com.gzus.image_station_backend.error.ApiException;

/** 图片名称校验：去除首尾空白后 1–80 字符，禁止斜杠、反斜杠与控制字符。 */
public final class ImageNameValidator {

	private static final String MESSAGE = "图片名称须为1—80字符，不能包含斜杠或控制字符";

	private ImageNameValidator() {
	}

	public static String validate(String raw) {
		if (raw == null) {
			throw ApiException.validationError(MESSAGE);
		}
		String name = raw.strip();
		if (name.isEmpty() || name.length() > 80) {
			throw ApiException.validationError(MESSAGE);
		}
		for (int i = 0; i < name.length(); i++) {
			char c = name.charAt(i);
			if (c == '/' || c == '\\' || Character.isISOControl(c)) {
				throw ApiException.validationError(MESSAGE);
			}
		}
		return name;
	}

}
