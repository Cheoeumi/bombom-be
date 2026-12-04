package com.bombom.child;

import java.util.List;

/**
 * 아이 프로필 응답 (스펙 4장 POST /api/children 응답). character_desc 는 내려주지 않는다.
 */
public record ChildResponse(
	Long id,
	String name,
	int age,
	Gender gender,
	String likes,
	List<Fear> fears
) {

	public static ChildResponse from(Child child) {
		return new ChildResponse(child.getId(), child.getName(), child.getAgeValue(), child.getGender(),
			child.getLikes(), List.copyOf(child.getFears()));
	}
}
