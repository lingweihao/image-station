package com.gzus.image_station_backend.dto;

/** 更名请求体；name 必填校验走 ImageNameValidator。 */
public record RenameImageRequest(String name) {
}
