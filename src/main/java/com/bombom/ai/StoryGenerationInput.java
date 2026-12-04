package com.bombom.ai;

import java.util.List;

import com.bombom.child.Fear;
import com.bombom.story.Companion;
import com.bombom.story.PlaceType;

/**
 * 문장 생성 AI에 보내는 값 (스펙 6-1 프롬프트 구성 3). 여기 없는 정보는 AI에 보내지 않는다 (CLAUDE.md 3장).
 */
public record StoryGenerationInput(
	String childName,
	int childAge,
	String likes,
	List<Fear> fears,
	PlaceType placeType,
	String placeName,
	Companion companion,
	String reason,
	String placeNotes,
	List<RecentVisit> recentVisits
) {

	public StoryRuleContext ruleContext() {
		return new StoryRuleContext(childName, companion, placeType, java.util.Set.copyOf(fears));
	}
}
