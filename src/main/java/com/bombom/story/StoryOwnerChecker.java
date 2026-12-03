package com.bombom.story;

import org.springframework.stereotype.Component;

import com.bombom.child.ChildService;
import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 이야기 소유자 확인 (story → child → user_id, DB.md 1장). 그림책 조회·문장 고치기·쪽 빼기에서 함께 쓴다.
 * 다른 사용자의 이야기면 FORBIDDEN. 로그에는 storyId·userId 만 남긴다 (CLAUDE.md 3장 개인정보).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StoryOwnerChecker {

	private final ChildService childService;

	public void check(Long userId, Story story) {
		try {
			childService.getMyChild(userId, story.getChildId());
		} catch (BusinessException e) {
			if (e.getErrorCode() == ErrorCode.FORBIDDEN) {
				log.warn("다른 사용자의 이야기 접근 시도: storyId={}, userId={}", story.getId(), userId);
			}
			throw e;
		}
	}
}
