package com.bombom.story;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 서버 시작 시, 이전 실행에서 끝나지 못한 장면 그림(PENDING)을 FAILED 로 바꾼다 (#10).
 * 배포·Render 절전으로 생성 도중 서버가 꺼지면 그 쪽이 영원히 PENDING 으로 남아
 * 그림책 화면이 2초마다 끝없이 다시 조회하게 된다. FAILED 면 화면은 기본 일러스트를 보여 준다.
 * 인스턴스 1개(Render Free) 기준이다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StaleSceneImageRecovery {

	private final StoryPageRepository storyPageRepository;

	@EventListener(ApplicationReadyEvent.class)
	@Transactional
	public void failStalePendingImages() {
		int count = storyPageRepository.failAllPendingImages();
		if (count > 0) {
			log.info("끝나지 못한 장면 그림을 FAILED 로 바꿈: pages={}", count);
		}
	}
}
