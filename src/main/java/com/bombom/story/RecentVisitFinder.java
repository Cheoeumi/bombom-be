package com.bombom.story;

import java.util.List;

import com.bombom.ai.RecentVisit;

/**
 * 같은 아이·같은 장소 종류의 최근 방문 기록 3개 (F-05 반영, 스펙 6-1 프롬프트 구성 3).
 */
public interface RecentVisitFinder {

	int LIMIT = 3;

	List<RecentVisit> findRecent(Long childId, PlaceType placeType);
}
