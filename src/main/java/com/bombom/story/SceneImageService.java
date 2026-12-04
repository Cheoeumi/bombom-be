package com.bombom.story;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.bombom.ai.AiConfig;
import com.bombom.ai.AiProperties;
import com.bombom.ai.ImageAiClient;
import com.bombom.ai.JpegConverter;
import com.bombom.ai.ScenePromptBuilder;
import com.bombom.child.Child;
import com.bombom.child.ChildRepository;
import com.bombom.image.Image;
import com.bombom.image.ImageKind;
import com.bombom.image.ImageRepository;
import com.bombom.image.ImageService;

import lombok.extern.slf4j.Slf4j;

/**
 * 장면 그림 비동기 생성 (F-03 동작 3, 스펙 6-2).
 * - 이야기가 커밋된 뒤 시작한다 (StoryCreatedEvent).
 * - 1쪽을 먼저 만든다 (참고 이미지: 업로드 사진 최대 3장).
 * - 나머지 쪽은 병렬로 만든다 (참고 이미지: 1쪽 그림 + 업로드 사진, 총 4장 이하) → 캐릭터 일관성.
 * - 쪽마다 결과를 받는 즉시 JPEG(품질 85)로 저장하고 DONE, 실패하면 FAILED (클라이언트가 1회 재시도).
 * - 스레드 풀은 동시 4개. 기다리는 작업이 스레드를 붙잡지 않도록 CompletableFuture 로 이어 붙인다.
 * 로그에는 ID만 남긴다 (CLAUDE.md 3장).
 */
@Slf4j
@Service
public class SceneImageService {

	private static final int MAX_REFERENCES = 4;

	private final StoryRepository storyRepository;
	private final StoryPageRepository storyPageRepository;
	private final ChildRepository childRepository;
	private final ImageRepository imageRepository;
	private final ImageService imageService;
	private final ImageAiClient imageAiClient;
	private final ScenePromptBuilder scenePromptBuilder;
	private final AiProperties aiProperties;
	private final TransactionTemplate transactionTemplate;
	private final Executor executor;

	public SceneImageService(StoryRepository storyRepository, StoryPageRepository storyPageRepository,
		ChildRepository childRepository, ImageRepository imageRepository, ImageService imageService,
		ImageAiClient imageAiClient, ScenePromptBuilder scenePromptBuilder, AiProperties aiProperties,
		TransactionTemplate transactionTemplate, @Qualifier(AiConfig.SCENE_IMAGE_EXECUTOR) Executor executor) {
		this.storyRepository = storyRepository;
		this.storyPageRepository = storyPageRepository;
		this.childRepository = childRepository;
		this.imageRepository = imageRepository;
		this.imageService = imageService;
		this.imageAiClient = imageAiClient;
		this.scenePromptBuilder = scenePromptBuilder;
		this.aiProperties = aiProperties;
		this.transactionTemplate = transactionTemplate;
		this.executor = executor;
	}

	/**
	 * 이야기 커밋 직후 호출된다. 준비 작업(조회)까지 모두 전용 스레드 풀에서 하므로
	 * 요청 스레드는 바로 응답하고, 그림 쪽 오류가 이야기 생성 응답에 영향을 주지 않는다.
	 */
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onStoryCreated(StoryCreatedEvent event) {
		generateAll(event.storyId());
	}

	/** 이야기의 모든 쪽 그림 생성을 시작한다. 모든 쪽이 끝나면 완료되는 future (테스트에서 기다릴 때 사용) */
	public CompletableFuture<Void> generateAll(Long storyId) {
		return CompletableFuture
			.supplyAsync(() -> transactionTemplate.execute(status -> loadJob(storyId)), executor)
			.thenCompose(this::generatePages)
			.exceptionally(error -> {
				log.warn("장면 그림 생성 준비 실패: storyId={}, reason={}", storyId, error.getClass().getSimpleName());
				return null;
			});
	}

	private CompletableFuture<Void> generatePages(SceneJob job) {
		if (job == null || job.pages().isEmpty()) {
			return CompletableFuture.completedFuture(null);
		}
		log.info("장면 그림 생성 시작: storyId={}, pages={}, uploads={}", job.storyId(), job.pages().size(),
			job.uploads().size());

		ScenePage first = job.pages().get(0);
		List<ScenePage> rest = job.pages().subList(1, job.pages().size());
		return CompletableFuture
			.supplyAsync(() -> generatePage(job, first, null), executor)
			.thenCompose(firstJpeg -> CompletableFuture.allOf(rest.stream()
				.map(page -> CompletableFuture.runAsync(() -> generatePage(job, page, firstJpeg), executor))
				.toArray(CompletableFuture[]::new)))
			.whenComplete((ignored, error) -> log.info("장면 그림 생성 끝: storyId={}", job.storyId()));
	}

	/** 한 쪽 그림을 만들어 저장한다. 성공하면 JPEG 바이트, 실패하면 null */
	private byte[] generatePage(SceneJob job, ScenePage page, byte[] firstPageJpeg) {
		// 1쪽 그림은 동행자를 그리는 쪽에만 참고로 넣는다. 동행자가 없는 장면(예: 진료 의자)에 넣으면
		// 1쪽의 엄마·아빠 얼굴이 치과 의사·미용사 같은 다른 어른에게 옮겨 가 "엄마가 둘"처럼 보인다 (#43).
		// 직원이 일하는 장면은 동행자를 그리지 않으므로 넣지 않는다 (#53).
		boolean useFirstPage = firstPageJpeg != null
			&& ScenePromptBuilder.drawsCompanion(job.companion(), job.placeType(), page.sceneType(), page.sceneDesc());
		List<byte[]> references = new ArrayList<>();
		if (useFirstPage) {
			references.add(firstPageJpeg);
		}
		job.uploads().stream().limit(MAX_REFERENCES - references.size()).forEach(references::add);

		String prompt = scenePromptBuilder.build(job.characterDesc(), job.companion(), job.placeType(),
			page.sceneType(), page.sceneDesc(), !job.uploads().isEmpty(), useFirstPage);
		if (aiProperties.logRaw()) {
			log.info("[AI 원문] 장면 그림 프롬프트 storyId={}, pageId={}\n{}", job.storyId(), page.pageId(), prompt);
		}

		try {
			byte[] jpeg = JpegConverter.toJpeg(imageAiClient.generate(prompt, references));
			transactionTemplate.executeWithoutResult(status -> {
				Image image = imageService.save(job.userId(), ImageKind.SCENE, "image/jpeg", jpeg);
				storyPageRepository.findById(page.pageId()).ifPresent(p -> p.markImageDone(image.getId()));
			});
			log.info("장면 그림 저장: storyId={}, pageId={}", job.storyId(), page.pageId());
			return jpeg;
		} catch (RuntimeException e) {
			// AiCallException(키 없음·호출 실패·형식 오류)과 저장 오류 모두 이 쪽만 FAILED 로 두고 다른 쪽은 계속 만든다
			log.warn("장면 그림 실패: storyId={}, pageId={}, reason={}", job.storyId(), page.pageId(),
				e.getClass().getSimpleName());
			transactionTemplate.executeWithoutResult(status ->
				storyPageRepository.findById(page.pageId()).ifPresent(StoryPage::markImageFailed));
			return null;
		}
	}

	private SceneJob loadJob(Long storyId) {
		Story story = storyRepository.findById(storyId).orElse(null);
		if (story == null) {
			return null;
		}
		Child child = childRepository.findById(story.getChildId()).orElse(null);
		if (child == null) {
			return null;
		}
		List<ScenePage> pages = storyPageRepository.findByStoryIdOrderByPageNoAsc(storyId).stream()
			.filter(page -> page.getImageStatus() == ImageStatus.PENDING)
			.map(page -> new ScenePage(page.getId(), page.getSceneType(), page.getSceneDesc()))
			.toList();
		List<byte[]> uploads = story.getUploadImageIds().isEmpty() ? List.of()
			: imageRepository.findAllById(story.getUploadImageIds()).stream()
				.filter(image -> image.getKind() == ImageKind.UPLOAD && image.isOwnedBy(child.getUserId()))
				.map(Image::getData)
				.toList();
		return new SceneJob(storyId, child.getUserId(), child.getCharacterDesc(), story.getCompanion(),
			story.getPlaceType(), pages, uploads);
	}

	private record SceneJob(Long storyId, Long userId, String characterDesc, Companion companion, PlaceType placeType,
		List<ScenePage> pages, List<byte[]> uploads) {
	}

	private record ScenePage(Long pageId, SceneType sceneType, String sceneDesc) {
	}
}
