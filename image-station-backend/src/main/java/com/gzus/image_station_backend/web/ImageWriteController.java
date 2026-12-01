package com.gzus.image_station_backend.web;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.gzus.image_station_backend.dto.ImageResponse;
import com.gzus.image_station_backend.dto.RenameImageRequest;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.service.ImageWriteService;
import com.gzus.image_station_backend.service.JwtService;

@RestController
@RequestMapping("/api/images")
@Tag(name = "图片写入", description = "上传图片与修改图片名称")
public class ImageWriteController {

	private final ImageWriteService imageWriteService;

	public ImageWriteController(ImageWriteService imageWriteService) {
		this.imageWriteService = imageWriteService;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ApiResponses({ @ApiResponse(responseCode = "201", description = "上传成功", content = @Content(schema = @Schema(implementation = ImageResponse.class))),
			@ApiResponse(responseCode = "400", description = "文件为空或名称非法", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "401", description = "未登录", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "413", description = "超过5MiB", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "415", description = "非PNG/JPEG/WebP", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))) })
	public ResponseEntity<ImageResponse> upload(@RequestParam(value = "file", required = false) MultipartFile file,
			@RequestParam(value = "name", required = false) String name,
			@AuthenticationPrincipal JwtService.AuthPrincipal principal) {
		if (file == null) {
			throw ApiException.validationError("缺少上传文件字段 file");
		}
		requirePrincipal(principal);
		return ResponseEntity.status(201).body(ImageResponse.from(imageWriteService.upload(file, name, principal.id())));
	}

	@PatchMapping("/{id}")
	@ApiResponses({ @ApiResponse(responseCode = "200", description = "更名成功", content = @Content(schema = @Schema(implementation = ImageResponse.class))),
			@ApiResponse(responseCode = "400", description = "名称非法", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "401", description = "未登录", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "图片不存在或不属于当前用户", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))) })
	public ImageResponse rename(@PathVariable long id, @RequestBody RenameImageRequest request,
			@AuthenticationPrincipal JwtService.AuthPrincipal principal) {
		requirePrincipal(principal);
		return ImageResponse.from(imageWriteService.rename(id, request == null ? null : request.name(), principal.id()));
	}

	private static void requirePrincipal(JwtService.AuthPrincipal principal) {
		if (principal == null) {
			throw ApiException.unauthorized();
		}
	}

}
