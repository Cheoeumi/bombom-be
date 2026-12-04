package com.bombom.ai;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

	public static final String SCENE_IMAGE_EXECUTOR = "sceneImageExecutor";

	/** 장면 그림 생성 전용 스레드 풀 (CLAUDE.md 5장: 동시 4개) */
	@Bean(SCENE_IMAGE_EXECUTOR)
	public ThreadPoolTaskExecutor sceneImageExecutor(AiProperties aiProperties) {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		int concurrency = aiProperties.cloudflare().concurrency();
		executor.setCorePoolSize(concurrency);
		executor.setMaxPoolSize(concurrency);
		executor.setThreadNamePrefix("scene-image-");
		executor.setWaitForTasksToCompleteOnShutdown(false);
		executor.initialize();
		return executor;
	}
}
