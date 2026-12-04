package com.bombom.image;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.bombom.auth.LoginUser;

import lombok.RequiredArgsConstructor;

/**
 * 장소 사진 업로드 (F-03)와 이미지 조회 (F-03, F-04, F-06)
 */
@RestController
@RequiredArgsConstructor
public class ImageController {

	/** 같은 ID의 이미지는 바뀌지 않으므로 하루 동안 브라우저 캐시 (CLAUDE.md 5장 이미지 저장) */
	static final String IMAGE_CACHE_CONTROL = "private, max-age=86400";

	private final ImageService imageService;

	/**
	 * multipart/form-data 의 file 필드로 받는다.
	 * 파일이 없거나 multipart 가 아닌 요청도 IMAGE_INVALID 로 응답하도록 required=false 로 받고 Service 에서 검사한다.
	 */
	@PostMapping("/api/uploads")
	@ResponseStatus(HttpStatus.CREATED)
	public UploadResponse upload(@AuthenticationPrincipal LoginUser loginUser,
		@RequestParam(value = "file", required = false) MultipartFile file) {
		return new UploadResponse(imageService.upload(loginUser.getId(), file));
	}

	@GetMapping("/api/images/{imageId}")
	public ResponseEntity<byte[]> getImage(@AuthenticationPrincipal LoginUser loginUser,
		@PathVariable Long imageId) {
		ImageFile image = imageService.getImage(loginUser.getId(), imageId);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(image.contentType()))
			.header(HttpHeaders.CACHE_CONTROL, IMAGE_CACHE_CONTROL)
			.body(image.data());
	}
}
