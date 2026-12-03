package com.bombom.image;

/**
 * GET /api/images/{imageId} 로 내려줄 이미지 (Content-Type + 바이트).
 * 이미지 바이트가 로그에 찍히지 않도록 toString 은 크기만 보여 준다.
 */
public record ImageFile(String contentType, byte[] data) {

	@Override
	public String toString() {
		return "ImageFile[contentType=" + contentType + ", size=" + data.length + "]";
	}
}
