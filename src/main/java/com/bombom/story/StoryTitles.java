package com.bombom.story;

import java.util.Map;

/**
 * 이야기 제목 "{이름}이의 {장소} 가는 날" (스펙 3장 "정해 둘 것").
 * 이름 끝 글자에 받침이 있으면 '이'를 붙이고 없으면 붙이지 않는다 (서준 → 서준이, 민지 → 민지).
 */
public final class StoryTitles {

	private static final Map<PlaceType, String> PLACE_LABELS = Map.of(
		PlaceType.DENTIST, "치과",
		PlaceType.HAIR, "미용실",
		PlaceType.MART, "마트");

	private StoryTitles() {
	}

	public static String of(String childName, PlaceType placeType) {
		return callName(childName) + "의 " + PLACE_LABELS.get(placeType) + " 가는 날";
	}

	/** 부르는 이름에 받침이 있으면 '이'를 붙인다. 한글이 아니면 그대로 둔다 */
	static String callName(String name) {
		char last = name.charAt(name.length() - 1);
		boolean hangul = last >= 0xAC00 && last <= 0xD7A3;
		boolean hasFinalConsonant = hangul && (last - 0xAC00) % 28 != 0;
		return hasFinalConsonant ? name + "이" : name;
	}
}
