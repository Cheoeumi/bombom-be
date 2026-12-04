package com.bombom.story;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 문장 고치기·쪽 빼기 (F-04, S5).
 * 로그에는 storyId·pageNo·userId 만 남기고 문장 내용은 남기지 않는다 (CLAUDE.md 3장 개인정보).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StoryPageService {

	private final StoryRepository storyRepository;
	private final StoryPageRepository storyPageRepository;
	private final StoryOwnerChecker storyOwnerChecker;

	/**
	 * PATCH /api/stories/{storyId}/pages/{pageNo}. 본문(text)만 바꾸고 edited=true.
	 * 장면 그림(image_id·image_status)·처음이 한마디·문장 유형·장면 종류는 그대로 둔다.
	 * 없는 이야기·쪽은 STORY_NOT_FOUND, 다른 사용자의 이야기는 FORBIDDEN.
	 * 쪽 빼기와 같은 이야기 행 잠금을 잡아, 번호가 당겨지는 중에 다른 쪽을 고치지 않게 순서대로 실행한다.
	 * text 는 요청 DTO 에서 앞뒤 공백을 지우고 비어 있지 않은지 검사한 값이다 (StoryPageTextRequest).
	 */
	@Transactional
	public StoryPageTextResponse editText(Long userId, Long storyId, int pageNo, String text) {
		Story story = storyRepository.findByIdForUpdate(storyId)
			.orElseThrow(() -> new BusinessException(ErrorCode.STORY_NOT_FOUND));
		storyOwnerChecker.check(userId, story);
		StoryPage page = findPage(storyId, pageNo);
		page.editText(text);
		storyPageRepository.flush();
		log.info("문장 고치기: storyId={}, pageNo={}, userId={}", storyId, pageNo, userId);
		return StoryPageTextResponse.from(page);
	}

	/**
	 * DELETE /api/stories/{storyId}/pages/{pageNo}. 쪽을 지우고 뒤 쪽 번호를 1씩 당긴다.
	 * 쪽이 1개뿐이면 LAST_PAGE_CANNOT_DELETE. 지운 쪽의 장면 그림(images 행)은 지우지 않는다.
	 * UNIQUE (story_id, page_no) 는 DEFERRABLE 이 아니므로(V4), 지운 뒤 번호가 작은 쪽부터 한 쪽씩 바꾸고
	 * 매번 flush 해 UPDATE 순서를 보장한다 (DB.md 3-5).
	 * 이야기 행을 잠가 같은 이야기의 쪽 빼기가 동시에 실행되지 않게 한다.
	 */
	@Transactional
	public StoryResponse deletePage(Long userId, Long storyId, int pageNo) {
		Story story = storyRepository.findByIdForUpdate(storyId)
			.orElseThrow(() -> new BusinessException(ErrorCode.STORY_NOT_FOUND));
		storyOwnerChecker.check(userId, story);
		List<StoryPage> pages = storyPageRepository.findByStoryIdOrderByPageNoAsc(storyId);
		StoryPage target = pages.stream()
			.filter(page -> page.getPageNoValue() == pageNo)
			.findFirst()
			.orElseThrow(() -> new BusinessException(ErrorCode.STORY_NOT_FOUND));
		if (pages.size() <= 1) {
			throw new BusinessException(ErrorCode.LAST_PAGE_CANNOT_DELETE);
		}

		storyPageRepository.delete(target);
		storyPageRepository.flush();

		List<StoryPage> remaining = new ArrayList<>();
		for (StoryPage page : pages) {
			if (page == target) {
				continue;
			}
			if (page.getPageNoValue() > pageNo) {
				page.changePageNo(page.getPageNoValue() - 1);
				storyPageRepository.flush();
			}
			remaining.add(page);
		}
		log.info("쪽 빼기: storyId={}, pageNo={}, userId={}", storyId, pageNo, userId);
		return StoryResponse.of(story, remaining);
	}

	private StoryPage findPage(Long storyId, int pageNo) {
		if (pageNo < 1 || pageNo > Short.MAX_VALUE) {
			throw new BusinessException(ErrorCode.STORY_NOT_FOUND);
		}
		return storyPageRepository.findByStoryIdAndPageNo(storyId, (short)pageNo)
			.orElseThrow(() -> new BusinessException(ErrorCode.STORY_NOT_FOUND));
	}
}
