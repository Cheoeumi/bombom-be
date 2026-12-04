package com.bombom.story;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 함께 가는 사람 (스펙 3장 companion) */
@Getter
@RequiredArgsConstructor
public enum Companion {
	MOM("엄마"),
	DAD("아빠");

	/** 문장에 나오는 호칭 */
	private final String label;
}
