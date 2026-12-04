package com.bombom.ai;

import java.util.Set;

import com.bombom.child.Fear;
import com.bombom.story.Companion;
import com.bombom.story.PlaceType;

/**
 * 규칙 점검에 필요한 이번 이야기의 정보.
 *
 * @param childName 아이의 부르는 이름
 * @param companion 함께 가는 사람
 * @param placeType 가는 곳
 * @param fears     프로필의 미리 알려 줄 것
 */
public record StoryRuleContext(
	String childName,
	Companion companion,
	PlaceType placeType,
	Set<Fear> fears
) {
}
