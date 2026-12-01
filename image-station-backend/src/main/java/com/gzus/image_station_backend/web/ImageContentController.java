package com.gzus.image_station_backend.web;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.gzus.image_station_backend.entity.Image;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.repository.ImageRepository;
import com.gzus.image_station_backend.service.ImageContentService;
import com.gzus.image_station_backend.service.JwtService;

/** 图片内容（预览，含即时缩放与协商缓存）与原图下载。归属校验统一 404，不暴露存在性。 */
@RestController
@RequestMapping("/api/images")
@Tag(name = "图片内容", description = "预览内容（可选宽度缩放）与原图下载")
public class ImageContentController {

	private final ImageRepository imageRepository;
	private final ImageContentService imageContentService;

	public ImageContentController(ImageRepository imageRepository, ImageContentService imageContentService) {
		this.imageRepository = imageRepository;
		this.imageContentService = imageContentService;
	}

	@GetMapping("/{id}/content")
	@Operation(summary = "获取图片内容（预览）", description = "width 仅接受 160/480/960，命中时即时缩放为 JPEG；其余情况原样返回原图字节")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "图片二进制流", content = {
					@Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
					@Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary")),
					@Content(mediaType = "image/webp", schema = @Schema(type = "string", format = "binary")) }),
			@ApiResponse(responseCode = "304", description = "ETag 命中，无响应体"),
			@ApiResponse(responseCode = "401", description = "未登录", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "图片不存在、不属于当前用户或存储文件缺失", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))) })
	public ResponseEntity<byte[]> content(@PathVariable long id,
			@Parameter(description = "缩放宽度，仅接受 160/480/960；缺省、非法值或原图更宽不足时回落原图") @RequestParam(value = "width", required = false) String width,
			@AuthenticationPrincipal JwtService.AuthPrincipal principal, WebRequest request) {
		Image image = requireOwned(id, principal);
		String etag = "W/\"" + image.getId() + "-" + image.getUploadTime().toEpochMilli() + "\"";
		if (request.checkNotModified(etag)) {
			return null;
		}
		ImageContentService.ImageContent content = imageContentService.content(principal.id(), image, width);
		return ResponseEntity.ok().eTag(etag).header(HttpHeaders.CACHE_CONTROL, "private")
				.contentType(MediaType.parseMediaType(content.contentType())).body(content.bytes());
	}

	@GetMapping("/{id}/download")
	@Operation(summary = "下载原图", description = "返回原始字节，文件名以 name 为准并按 type 补扩展")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "原图二进制流", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary"))),
			@ApiResponse(responseCode = "401", description = "未登录", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "图片不存在、不属于当前用户或存储文件缺失", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))) })
	public ResponseEntity<byte[]> download(@PathVariable long id,
			@AuthenticationPrincipal JwtService.AuthPrincipal principal) {
		Image image = requireOwned(id, principal);
		byte[] bytes = imageContentService.originalBytes(principal.id(), image);
		ContentDisposition disposition = ContentDisposition.attachment()
				.filename(imageContentService.downloadName(image), StandardCharsets.UTF_8).build();
		return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
				.contentType(MediaType.parseMediaType(image.getType())).body(bytes);
	}

	private Image requireOwned(long id, JwtService.AuthPrincipal principal) {
		if (principal == null) {
			throw ApiException.unauthorized();
		}
		return imageRepository.findByIdAndUserId(id, principal.id()).orElseThrow(ApiException::imageNotFound);
	}

}
