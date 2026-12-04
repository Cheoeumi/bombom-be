package com.bombom.visit;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bombom.ai.RecentVisit;
import com.bombom.story.PlaceType;
import com.bombom.story.RecentVisitFinder;

import lombok.RequiredArgsConstructor;

/**
 * 같은 아이·같은 장소 종류의 최근 방문 기록 3개를 문장 생성 프롬프트에 넣는다 (F-05).
 */
@Component
@RequiredArgsConstructor
public class JpaRecentVisitFinder implements RecentVisitFinder {

	private final VisitRepository visitRepository;

	@Override
	@Transactional(readOnly = true)
	public List<RecentVisit> findRecent(Long childId, PlaceType placeType) {
		return visitRepository.findRecent(childId, placeType, PageRequest.of(0, LIMIT)).stream()
			.map(v -> new RecentVisit(v.getVisitedOn(), v.getFeeling(), v.getWentWell(), v.getHardPoints()))
			.toList();
	}
}
