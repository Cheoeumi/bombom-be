package com.bombom.ai;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 설정 (application.yml 의 bombom.ai). 키는 환경 변수로만 받는다 (CLAUDE.md 3장 비밀 값).
 *
 * @param logRaw     프롬프트·응답 원문 로그 여부 (개발 프로필에서만 true)
 * @param groq       문장 생성 (Groq)
 * @param cloudflare 장면 그림 생성 (Cloudflare Workers AI)
 */
@ConfigurationProperties("bombom.ai")
public record AiProperties(boolean logRaw, Groq groq, Cloudflare cloudflare) {

	public record Groq(String baseUrl, String apiKey, String model, Duration timeout, double temperature) {
	}

	public record Cloudflare(String baseUrl, String accountId, String apiToken, String model, int width, int height,
		Duration timeout, int concurrency) {
	}
}
