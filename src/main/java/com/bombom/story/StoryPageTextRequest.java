package com.bombom.story;

import jakarta.validation.constraints.NotBlank;

/**
 * 문장 고치기 요청 (스펙 4장 PATCH /api/stories/{storyId}/pages/{pageNo}).
 * text 만 받는다. 다른 필드가 와도 이 record 에 없으므로 무시된다 (스펙 5장 F-04 수정 범위).
 * 길이: 스펙 5장 F-04 에 입력 조건이 없고 DB.md 3-5 의 컬럼은 TEXT 라 길이 제한을 두지 않는다 (필수만 검사).
 * 앞뒤 공백은 검증 전에 strip() 으로 지운다. @NotBlank 는 이 값을 검사하므로, 전각 공백(U+3000)처럼
 * strip() 이 지우는 공백만 보내도 400 이 되고, 저장되는 값과 검증하는 값이 같다.
 */
public record StoryPageTextRequest(
	@NotBlank(message = "문장을 입력해 주세요.")
	String text
) {

	public StoryPageTextRequest {
		text = text == null ? null : text.strip();
	}
}
