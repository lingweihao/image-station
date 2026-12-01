package com.gzus.image_station_backend.storage;

/** 原图字节持久存储；实现可为本地磁盘或对象存储。 */
public interface ImageStorage {

	void save(long userId, long imageId, String mime, byte[] content);

	byte[] read(long userId, long imageId, String mime);

}
