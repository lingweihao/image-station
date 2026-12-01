package com.gzus.image_station_backend.error;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

	private final HttpStatus status;
	private final String code;

	public ApiException(HttpStatus status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}

	public static ApiException validationError(String message) {
		return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
	}

	public static ApiException emailExists() {
		return new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS", "该邮箱已被注册，请直接登录");
	}

	public static ApiException usernameExists() {
		return new ApiException(HttpStatus.CONFLICT, "USERNAME_EXISTS", "该用户名已被占用，请直接登录或更换用户名");
	}

	public static ApiException invalidCredentials() {
		return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "用户名/邮箱或密码错误");
	}

	public static ApiException unauthorized() {
		return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "未登录或登录状态已失效，请重新登录");
	}

	public static ApiException imageNotFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "图片不存在或已被删除");
	}

	public static ApiException fileTooLarge() {
		return new ApiException(HttpStatus.CONTENT_TOO_LARGE, "FILE_TOO_LARGE", "图片文件不能超过5MiB");
	}

	public static ApiException unsupportedMediaType() {
		return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "仅支持PNG、JPEG、WebP格式的图片");
	}

}
