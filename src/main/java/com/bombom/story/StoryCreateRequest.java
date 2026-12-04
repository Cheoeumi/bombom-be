package com.bombom.story;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * POST /api/stories 요청 (스펙 4장, F-03 입력 조건).
 * 코드 값(placeType, companion)이 스펙 3장 값이 아니면 JSON 변환 단계에서 400 VALIDATION_FAILED.
 */
public record StoryCreateRequest(
	@NotNull(message = "아이 정보가 없어요.")
	Long childId,

	@NotNull(message = "가는 곳을 골라 주세요.")
	PlaceType placeType,

	@NotNull(message = "함께 가는 사람을 골라 주세요.")
	Companion companion,

	@Size(max = 20, message = "장소 이름은 20자 이내로 입력해 주세요.")
	String placeName,

	@NotBlank(message = "어떤 일로 가는지 입력해 주세요.")
	@Size(max = 50, message = "어떤 일로 가는지는 50자 이내로 입력해 주세요.")
	String reason,

	@Size(max = 3, message = "장소 사진은 3장까지 올릴 수 있어요.")
	List<@NotNull Long> uploadImageIds,

	@Size(max = 200, message = "장소에 대해 아는 것은 200자 이내로 입력해 주세요.")
	String placeNotes
) {

	/** 앞뒤 공백을 지우고, 빈 선택 입력은 null 로 바꾸고, 사진 ID 중복을 없앤 뒤 검증한다 */
	public StoryCreateRequest {
		placeName = blankToNull(placeName);
		reason = reason == null ? null : reason.strip();
		placeNotes = blankToNull(placeNotes);
		// 같은 사진을 두 번 보내도 한 번만 쓴다 (순서 유지)
		uploadImageIds = uploadImageIds == null ? List.of() : uploadImageIds.stream().distinct().toList();
	}

	private static String blankToNull(String value) {
		if (value == null) {
			return null;
		}
		String stripped = value.strip();
		return stripped.isEmpty() ? null : stripped;
	}
}
