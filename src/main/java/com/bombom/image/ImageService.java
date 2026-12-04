package com.bombom.image;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 업로드 사진·장면 그림 저장과 조회 (F-03, F-04, F-06).
 * 로그에는 imageId·userId 만 남긴다. 바이트·파일 이름은 남기지 않는다 (CLAUDE.md 3장 개인정보).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageService {

	/** 업로드 최대 크기: 1MB (1,048,576 바이트) */
	public static final long MAX_UPLOAD_BYTES = 1024 * 1024;

	private static final byte[] JPEG_SIGNATURE = {(byte)0xFF, (byte)0xD8, (byte)0xFF};
	private static final byte[] PNG_SIGNATURE = {(byte)0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

	private final ImageRepository imageRepository;

	/**
	 * 장소 사진 업로드 (POST /api/uploads). jpg·png, 1MB 이하가 아니면 IMAGE_INVALID.
	 * 형식은 요청의 Content-Type 과 파일 앞부분 바이트(시그니처)가 모두 맞아야 통과한다.
	 */
	@Transactional
	public Long upload(Long userId, MultipartFile file) {
		if (file == null || file.isEmpty() || file.getSize() > MAX_UPLOAD_BYTES) {
			throw new BusinessException(ErrorCode.IMAGE_INVALID);
		}
		byte[] data = readBytes(file);
		if (data.length == 0 || data.length > MAX_UPLOAD_BYTES) {
			throw new BusinessException(ErrorCode.IMAGE_INVALID);
		}
		String detected = detectContentType(data);
		String declared = normalize(file.getContentType());
		if (detected == null || !detected.equals(declared)) {
			throw new BusinessException(ErrorCode.IMAGE_INVALID);
		}
		return save(userId, ImageKind.UPLOAD, detected, data).getId();
	}

	/**
	 * 이미지를 저장한다. 업로드(UPLOAD)와 장면 그림(SCENE, 이야기 생성 흐름) 모두 이 메서드를 쓴다.
	 */
	@Transactional
	public Image save(Long userId, ImageKind kind, String contentType, byte[] data) {
		Image image = imageRepository.save(new Image(userId, kind, contentType, data));
		log.info("이미지 저장: imageId={}, userId={}, kind={}", image.getId(), userId, kind);
		return image;
	}

	/**
	 * 이미지 조회 (GET /api/images/{imageId}). 없으면 IMAGE_NOT_FOUND, 남의 것이면 FORBIDDEN.
	 */
	@Transactional(readOnly = true)
	public ImageFile getImage(Long userId, Long imageId) {
		Image image = imageRepository.findById(imageId)
			.orElseThrow(() -> new BusinessException(ErrorCode.IMAGE_NOT_FOUND));
		if (!image.isOwnedBy(userId)) {
			log.warn("다른 사용자의 이미지 조회 시도: imageId={}, userId={}", imageId, userId);
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		return new ImageFile(image.getContentType(), image.getData());
	}

	/**
	 * 이야기 생성(#8)에 쓸 업로드 사진 확인. 없거나 업로드 사진(UPLOAD)이 아니면 IMAGE_NOT_FOUND,
	 * 다른 사용자의 사진이면 FORBIDDEN. 이미지 바이트는 읽지 않는다.
	 */
	@Transactional(readOnly = true)
	public void checkUploads(Long userId, List<Long> imageIds) {
		if (imageIds.isEmpty()) {
			return;
		}
		Map<Long, ImageOwner> owners = imageRepository.findOwnersByIds(imageIds).stream()
			.collect(Collectors.toMap(ImageOwner::id, owner -> owner));
		for (Long imageId : imageIds) {
			ImageOwner owner = owners.get(imageId);
			if (owner == null || owner.kind() != ImageKind.UPLOAD) {
				throw new BusinessException(ErrorCode.IMAGE_NOT_FOUND);
			}
			if (!owner.userId().equals(userId)) {
				log.warn("다른 사용자의 업로드 사진 사용 시도: imageId={}, userId={}", imageId, userId);
				throw new BusinessException(ErrorCode.FORBIDDEN);
			}
		}
	}

	private byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		} catch (IOException e) {
			// 예외 메시지에 파일 이름이 들어갈 수 있어 남기지 않는다
			log.warn("업로드 파일을 읽지 못함");
			throw new BusinessException(ErrorCode.IMAGE_INVALID);
		}
	}

	/** 파일 앞부분 바이트로 형식을 판별한다. jpg·png 가 아니면 null */
	static String detectContentType(byte[] data) {
		if (startsWith(data, JPEG_SIGNATURE)) {
			return MediaType.IMAGE_JPEG_VALUE;
		}
		if (startsWith(data, PNG_SIGNATURE)) {
			return MediaType.IMAGE_PNG_VALUE;
		}
		return null;
	}

	private static boolean startsWith(byte[] data, byte[] signature) {
		return data.length >= signature.length
			&& Arrays.equals(data, 0, signature.length, signature, 0, signature.length);
	}

	/** "image/jpeg; charset=..." 같은 값에서 형식만 꺼낸다. "image/jpg"는 image/jpeg 로 본다 */
	private static String normalize(String contentType) {
		if (contentType == null) {
			return null;
		}
		String type = contentType.split(";", 2)[0].trim().toLowerCase();
		return "image/jpg".equals(type) ? MediaType.IMAGE_JPEG_VALUE : type;
	}
}
