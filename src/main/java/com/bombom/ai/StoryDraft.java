package com.bombom.ai;

import java.util.List;

/**
 * 문장 생성 AI가 준 결과 (스펙 6-1 출력 스키마). 점검 전이라 코드 값도 문자열로 받는다.
 */
public record StoryDraft(List<Page> pages) {

	public record Page(
		String text,
		String sentenceType,
		String guideLine,
		String sceneType,
		String sceneDesc
	) {
	}
}
