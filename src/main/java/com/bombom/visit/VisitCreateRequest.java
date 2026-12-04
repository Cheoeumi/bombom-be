package com.bombom.visit;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * POST /api/stories/{storyId}/visits 요청 (스펙 4장, F-05 입력 조건).
 * feeling 이 스펙 3장 값이 아니거나 날짜 형식(YYYY-MM-DD)이 틀리면 JSON 변환 단계에서 400 VALIDATION_FAILED.
 */
public record VisitCreateRequest(
	@NotNull(message = "다녀온 날을 입력해 주세요.")
	LocalDate visitedOn,

	@NotNull(message = "오늘 어땠는지 골라 주세요.")
	Feeling feeling,

	@Size(max = 200, message = "잘한 점은 200자 이내로 입력해 주세요.")
	String wentWell,

	@Size(max = 200, message = "다음에 더 알려 줄 것은 200자 이내로 입력해 주세요.")
	String hardPoints
) {

	/** 앞뒤 공백을 지우고, 비어 있으면 null 로 바꾼 뒤 검증한다 */
	public VisitCreateRequest {
		wentWell = blankToNull(wentWell);
		hardPoints = blankToNull(hardPoints);
	}

	private static String blankToNull(String value) {
		if (value == null) {
			return null;
		}
		String stripped = value.strip();
		return stripped.isEmpty() ? null : stripped;
	}
}
