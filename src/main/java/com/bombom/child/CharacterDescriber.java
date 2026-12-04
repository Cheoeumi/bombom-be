package com.bombom.child;

/**
 * 성별·나이로 영어 캐릭터 설명(character_desc)을 만든다 (스펙 3장 "정해 둘 것").
 * 모든 장면 그림에 같은 문장을 넣어 주인공 모습을 맞춘다. 이름 등 개인정보는 넣지 않는다.
 * 예: a 7-year-old Korean boy, short brown hair, yellow t-shirt, navy pants
 */
public final class CharacterDescriber {

	/** 남자아이 모습 (스펙 3장 예시 그대로) */
	static final String BOY_LOOK = "short brown hair, yellow t-shirt, navy pants";

	/** 여자아이 모습 (스펙에 예시가 없어 남자아이 예시와 같은 형식으로 정함) */
	static final String GIRL_LOOK = "shoulder-length brown hair, pink t-shirt, navy pants";

	private CharacterDescriber() {
	}

	public static String describe(Gender gender, int age) {
		return switch (gender) {
			case BOY -> "a " + age + "-year-old Korean boy, " + BOY_LOOK;
			case GIRL -> "a " + age + "-year-old Korean girl, " + GIRL_LOOK;
		};
	}
}
