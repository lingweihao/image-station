package com.gzus.image_station_backend.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.gzus.image_station_backend.entity.Image;

public interface ImageRepository extends JpaRepository<Image, Long> {

	Page<Image> findByUserId(Long userId, Pageable pageable);

	Optional<Image> findByIdAndUserId(Long id, Long userId);

}
