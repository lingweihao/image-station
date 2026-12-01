package com.gzus.image_station_backend.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.gzus.image_station_backend.dto.ImagePageResponse;
import com.gzus.image_station_backend.dto.ImageResponse;
import com.gzus.image_station_backend.error.ApiException;
import com.gzus.image_station_backend.service.ImageQueryService;
import com.gzus.image_station_backend.service.JwtService;

@RestController
@RequestMapping("/api/images")
@Tag(name = "图片查询", description = "分页获取图片列表与图片详情")
public class ImageQueryController {

	private final ImageQueryService imageQueryService;

	public ImageQueryController(ImageQueryService imageQueryService) {
		this.imageQueryService = imageQueryService;
	}

	@GetMapping
	@Operation(summary = "分页获取当前用户的图片列表")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "查询成功", content = @Content(schema = @Schema(implementation = ImagePageResponse.class))),
			@ApiResponse(responseCode = "400", description = "分页参数非法", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "401", description = "未登录", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))) })
	public ImagePageResponse list(
			@Parameter(description = "页码，不小于1的整数，缺省 1") @RequestParam(value = "page", required = false) String page,
			@Parameter(description = "每页条数，1—50的整数，缺省 12") @RequestParam(value = "size", required = false) String size,
			@AuthenticationPrincipal JwtService.AuthPrincipal principal) {
		requirePrincipal(principal);
		return imageQueryService.list(principal.id(), page, size);
	}

	@GetMapping("/{id}")
	@Operation(summary = "获取当前用户的图片详情")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "查询成功", content = @Content(schema = @Schema(implementation = ImageResponse.class))),
			@ApiResponse(responseCode = "401", description = "未登录", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "图片不存在或不属于当前用户", content = @Content(schema = @Schema(implementation = GlobalExceptionHandler.ErrorResponse.class))) })
	public ImageResponse detail(@PathVariable long id, @AuthenticationPrincipal JwtService.AuthPrincipal principal) {
		requirePrincipal(principal);
		return ImageResponse.from(imageQueryService.detail(id, principal.id()));
	}

	private static void requirePrincipal(JwtService.AuthPrincipal principal) {
		if (principal == null) {
			throw ApiException.unauthorized();
		}
	}

}
