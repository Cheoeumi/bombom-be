package com.bombom.visit;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 오늘 어땠나요? (스펙 3장 feeling) */
@Getter
@RequiredArgsConstructor
public enum Feeling {
	CALM("편안했어요"),
	A_LITTLE_HARD("조금 힘들었어요"),
	VERY_HARD("많이 힘들었어요");

	/** 프롬프트에 넣는 한국어 표현 */
	private final String label;
}
