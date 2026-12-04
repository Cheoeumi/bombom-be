package com.bombom.story;

import java.util.List;

import org.springframework.stereotype.Component;

import com.bombom.ai.RecentVisit;

/**
 * 방문 기록(#13)이 생기기 전까지 쓰는 빈 구현. #13에서 visits 테이블을 읽는 구현으로 바꾼다.
 */
@Component
public class EmptyRecentVisitFinder implements RecentVisitFinder {

	@Override
	public List<RecentVisit> findRecent(Long childId, PlaceType placeType) {
		return List.of();
	}
}
