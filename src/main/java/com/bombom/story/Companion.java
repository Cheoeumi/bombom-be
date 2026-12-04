package com.bombom.story;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 함께 가는 사람 (스펙 3장 companion) */
@Getter
@RequiredArgsConstructor
public enum Companion {
	MOM("엄마", "mother", "a Korean mother with long brown hair, orange top"),
	DAD("아빠", "father", "a Korean father with short black hair, blue shirt");

	/** 문장에 나오는 호칭 */
	private final String label;

	/** 장면 설명(sceneDesc)과 그림 프롬프트에서 부르는 영어 호칭 */
	private final String sceneRole;

	/** 장면 그림에 넣는 동행자 설명 (스펙 3장 "정해 둘 것": 서버 상수로 고정) */
	private final String sceneDesc;
}
