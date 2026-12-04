package com.bombom.ai;

import java.util.List;

/**
 * 장면 그림 AI. 테스트에서는 가짜 구현(mock)으로 바꾼다 (CLAUDE.md 7장).
 */
public interface ImageAiClient {

	/**
	 * 그림을 만들어 이미지 바이트를 돌려준다 (형식은 모델에 따라 다를 수 있음).
	 * 실패하면 1회 재시도하고, 그래도 실패하면 {@link AiCallException}.
	 *
	 * @param prompt          장면 프롬프트
	 * @param referenceImages 참고 이미지 (최대 4장, input_image_0~3 순서)
	 */
	byte[] generate(String prompt, List<byte[]> referenceImages);
}
