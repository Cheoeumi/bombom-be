package com.bombom.story;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bombom.child.ChildService;
import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 그림책 조회 (F-04, S5).
 * 그림책 화면이 2초마다 다시 부르므로 매 요청 DB 에서 최신 쪽 상태를 읽고, 이미지 바이트(images.data)는 읽지 않는다.
 * 로그에는 storyId·userId 만 남긴다 (CLAUDE.md 3장 개인정보).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StoryQueryService {

	private final StoryRepository storyRepository;
	private final StoryPageRepository storyPageRepository;
	private final ChildService childService;

	/**
	 * GET /api/stories/{storyId}. 없으면 STORY_NOT_FOUND, 다른 사용자의 이야기면 FORBIDDEN.
	 * 소유자는 story → child → user_id 로 확인한다 (DB.md 1장).
	 */
	@Transactional(readOnly = true)
	public StoryResponse getStory(Long userId, Long storyId) {
		Story story = storyRepository.findById(storyId)
			.orElseThrow(() -> new BusinessException(ErrorCode.STORY_NOT_FOUND));
		try {
			childService.getMyChild(userId, story.getChildId());
		} catch (BusinessException e) {
			if (e.getErrorCode() == ErrorCode.FORBIDDEN) {
				log.warn("다른 사용자의 이야기 조회 시도: storyId={}, userId={}", storyId, userId);
			}
			throw e;
		}
		List<StoryPage> pages = storyPageRepository.findByStoryIdOrderByPageNoAsc(storyId);
		return StoryResponse.of(story, pages);
	}
}
