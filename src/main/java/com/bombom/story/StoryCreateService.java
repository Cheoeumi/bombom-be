package com.bombom.story;

import java.util.ArrayList;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.bombom.ai.RecentVisit;
import com.bombom.ai.StoryDraft;
import com.bombom.ai.StoryGenerationInput;
import com.bombom.ai.StoryTextGenerator;
import com.bombom.child.Child;
import com.bombom.child.ChildService;
import com.bombom.image.ImageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 이야기 만들기 (F-03, POST /api/stories).
 * 1. 아이·업로드 사진 소유 확인 → 2. 트랜잭션 밖에서 문장 생성(AI) → 3. 짧은 트랜잭션으로 저장 →
 * 4. 커밋 후 장면 그림 비동기 생성 시작 (CLAUDE.md 5장 AI 호출).
 * 문장 생성이 재생성 후에도 실패하면 이야기를 저장하지 않고 502 AI_TEXT_FAILED (프런트는 "다시 만들기").
 * 로그에는 ID만 남긴다 (CLAUDE.md 3장).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StoryCreateService {

	private final ChildService childService;
	private final ImageService imageService;
	private final StoryTextGenerator storyTextGenerator;
	private final RecentVisitFinder recentVisitFinder;
	private final StoryRepository storyRepository;
	private final StoryPageRepository storyPageRepository;
	private final TransactionTemplate transactionTemplate;
	private final ApplicationEventPublisher eventPublisher;

	public StoryCreateResponse create(Long userId, StoryCreateRequest request) {
		Child child = childService.getMyChild(userId, request.childId());
		imageService.checkUploads(userId, request.uploadImageIds());
		List<RecentVisit> recentVisits = recentVisitFinder.findRecent(child.getId(), request.placeType());

		StoryGenerationInput input = new StoryGenerationInput(child.getName(), child.getAgeValue(), child.getLikes(),
			child.getFears(), request.placeType(), request.placeName(), request.companion(), request.reason(),
			request.placeNotes(), recentVisits);
		log.info("이야기 생성 시작: childId={}, userId={}, placeType={}, uploads={}, recentVisits={}",
			child.getId(), userId, request.placeType(), request.uploadImageIds().size(), recentVisits.size());

		StoryDraft draft = storyTextGenerator.generate(input);

		StoryCreateResponse response = transactionTemplate.execute(status -> save(child, request, draft));
		log.info("이야기 저장: storyId={}, childId={}, pages={}", response.id(), child.getId(), response.pages().size());
		return response;
	}

	private StoryCreateResponse save(Child child, StoryCreateRequest request, StoryDraft draft) {
		Story story = storyRepository.save(new Story(child.getId(), StoryTitles.of(child.getName(), request.placeType()),
			request.placeType(), request.placeName(), request.companion(), request.reason(), request.placeNotes(),
			request.uploadImageIds(), TextStatus.DONE));

		List<StoryPage> pages = new ArrayList<>();
		for (int i = 0; i < draft.pages().size(); i++) {
			StoryDraft.Page page = draft.pages().get(i);
			pages.add(new StoryPage(story.getId(), i + 1, page.text(), SentenceType.valueOf(page.sentenceType()),
				page.guideLine(), SceneType.valueOf(page.sceneType()), page.sceneDesc()));
		}
		storyPageRepository.saveAll(pages);
		storyPageRepository.flush();

		// 커밋된 뒤에 장면 그림 생성을 시작한다 (StoryCreatedEvent 리스너)
		eventPublisher.publishEvent(new StoryCreatedEvent(story.getId()));
		return StoryCreateResponse.of(story, pages);
	}
}
