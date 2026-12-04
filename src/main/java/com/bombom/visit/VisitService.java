package com.bombom.visit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;
import com.bombom.story.Story;
import com.bombom.story.StoryOwnerChecker;
import com.bombom.story.StoryRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 다녀온 뒤 기록 저장 (F-05). 기록을 남기면 이야기 상태가 VISITED 로 바뀌고,
 * 같은 아이·같은 장소 종류의 다음 이야기 생성 때 최근 3개가 프롬프트에 들어간다 (JpaRecentVisitFinder).
 * 기록 내용은 로그에 남기지 않는다 (CLAUDE.md 3장).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VisitService {

	private final StoryRepository storyRepository;
	private final StoryOwnerChecker storyOwnerChecker;
	private final VisitRepository visitRepository;

	/** 없는 이야기는 STORY_NOT_FOUND, 다른 사용자의 이야기는 FORBIDDEN */
	@Transactional
	public VisitCreateResponse create(Long userId, Long storyId, VisitCreateRequest request) {
		Story story = storyRepository.findById(storyId)
			.orElseThrow(() -> new BusinessException(ErrorCode.STORY_NOT_FOUND));
		storyOwnerChecker.check(userId, story);

		Visit visit = visitRepository.save(new Visit(storyId, request.visitedOn(), request.feeling(),
			request.wentWell(), request.hardPoints()));
		story.markVisited();
		storyRepository.flush();
		log.info("방문 기록 저장: visitId={}, storyId={}, userId={}", visit.getId(), storyId, userId);
		return new VisitCreateResponse(visit.getId(), story.getVisitStatus());
	}
}
