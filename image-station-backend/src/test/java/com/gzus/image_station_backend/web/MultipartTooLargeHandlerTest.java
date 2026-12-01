package com.gzus.image_station_backend.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.gzus.image_station_backend.error.ApiException;

/** 切片验证 multipart 超限映射为 413 FILE_TOO_LARGE，而非兜底 500。 */
class MultipartTooLargeHandlerTest {

	@RestController
	static class ThrowawayController {

		@PostMapping("/test/oversize")
		void oversize() {
			throw new MaxUploadSizeExceededException(5L * 1024 * 1024);
		}

		@PostMapping("/test/api-exception")
		void apiException() {
			throw ApiException.fileTooLarge();
		}
	}

	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ThrowawayController())
			.setControllerAdvice(new GlobalExceptionHandler()).build();

	@Test
	void maxUploadSizeExceededMapsTo413() throws Exception {
		mockMvc.perform(post("/test/oversize"))
				.andExpect(status().is(413))
				.andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"))
				.andExpect(jsonPath("$.message").isNotEmpty());
	}

	@Test
	void fileTooLargeApiExceptionAlsoMapsTo413() throws Exception {
		mockMvc.perform(post("/test/api-exception"))
				.andExpect(status().is(413))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
	}

}
