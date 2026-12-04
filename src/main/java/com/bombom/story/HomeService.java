package com.bombom.story;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bombom.child.Child;
import com.bombom.child.ChildResponse;
import com.bombom.child.ChildService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 홈 (아이의 책장) 조회 (F-06, S2).
 * 쪽 수·표지는 이야기마다 따로 조회하지 않고 이야기 ID 목록으로 한 번에 모아 조회한다 (N+1 방지).
 * images 테이블은 읽지 않는다 (표지는 story_pages.image_id 로 주소만 만든다).
 * 로그에는 childId·userId 만 남긴다 (CLAUDE.md 3장 개인정보).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HomeService {

	private final ChildService childService;
	private final StoryRepository storyRepository;
	private final StoryPageRepository storyPageRepository;

	/**
	 * GET /api/home?childId={childId}.
	 * childId 를 생략하면 계정의 첫 번째 아이(id 오름차순). 아이가 없으면 child null + 빈 목록.
	 * childId 를 지정했는데 없으면 CHILD_NOT_FOUND, 다른 사용자의 아이면 FORBIDDEN.
	 */
	@Transactional(readOnly = true)
	public HomeResponse getHome(Long userId, Long childId) {
		Optional<Child> found = childId == null
			? childService.findFirstChild(userId)
			: Optional.of(childService.getMyChild(userId, childId));
		if (found.isEmpty()) {
			log.debug("홈 조회: 아이 없음 userId={}", userId);
			return HomeResponse.empty();
		}
		Child child = found.get();
		List<Story> stories = storyRepository.findByChildIdOrderByCreatedAtDescIdDesc(child.getId());
		log.debug("홈 조회: childId={}, userId={}, stories={}", child.getId(), userId, stories.size());
		return new HomeResponse(ChildResponse.from(child), toStoryResponses(stories));
	}

	private List<HomeStoryResponse> toStoryResponses(List<Story> stories) {
		if (stories.isEmpty()) {
			return List.of();
		}
		List<Long> storyIds = stories.stream().map(Story::getId).toList();
		Map<Long, Long> pageCounts = storyPageRepository.countByStoryIds(storyIds).stream()
			.collect(Collectors.toMap(StoryPageCount::storyId, StoryPageCount::pageCount));
		Map<Long, Long> coverImageIds = storyPageRepository.findCoverImagesByStoryIds(storyIds).stream()
			.collect(Collectors.toMap(StoryCoverImage::storyId, StoryCoverImage::imageId));
		return stories.stream()
			.map(story -> HomeStoryResponse.of(story, pageCounts.getOrDefault(story.getId(), 0L),
				coverImageIds.get(story.getId())))
			.toList();
	}
}
