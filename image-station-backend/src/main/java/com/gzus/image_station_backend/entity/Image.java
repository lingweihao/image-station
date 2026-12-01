package com.gzus.image_station_backend.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

@Entity
@Table(name = "images", indexes = {
		@Index(name = "idx_images_user_upload", columnList = "user_id, upload_time, id") })
public class Image {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 归属用户 ID，由服务端从 Token 解析注入；不建实体关联，避免耦合 User。 */
	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(nullable = false, length = 80)
	private String name;

	@Column(nullable = false)
	private Long size;

	@Column(nullable = false, length = 32)
	private String type;

	@Column(name = "upload_time", nullable = false)
	private Instant uploadTime;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Long getUserId() {
		return userId;
	}

	public void setUserId(Long userId) {
		this.userId = userId;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public Long getSize() {
		return size;
	}

	public void setSize(Long size) {
		this.size = size;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public Instant getUploadTime() {
		return uploadTime;
	}

	public void setUploadTime(Instant uploadTime) {
		this.uploadTime = uploadTime;
	}

}
