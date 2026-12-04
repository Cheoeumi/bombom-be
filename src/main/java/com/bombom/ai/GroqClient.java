package com.bombom.ai;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

/**
 * Groq 문장 생성 (OpenAI 호환 chat completions). 타임아웃 20초, 실패하면 1회만 재시도 (CLAUDE.md 5장).
 * JSON 모드(response_format)로 JSON 하나만 받는다.
 */
@Slf4j
@Component
public class GroqClient implements TextAiClient {

	private static final int MAX_ATTEMPTS = 2;

	private final AiProperties.Groq properties;
	private final RestClient restClient;

	public GroqClient(AiProperties aiProperties) {
		this.properties = aiProperties.groq();
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(properties.timeout());
		factory.setReadTimeout(properties.timeout());
		this.restClient = RestClient.builder()
			.baseUrl(properties.baseUrl())
			.requestFactory(factory)
			.build();
	}

	@Override
	public String chat(List<ChatMessage> messages) {
		if (!StringUtils.hasText(properties.apiKey())) {
			throw new AiCallException("GROQ_API_KEY 가 설정되지 않았습니다.");
		}
		Map<String, Object> body = Map.of(
			"model", properties.model(),
			"temperature", properties.temperature(),
			"response_format", Map.of("type", "json_object"),
			"messages", messages.stream().map(m -> Map.of("role", m.role(), "content", m.content())).toList());

		RuntimeException last = null;
		for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
			try {
				JsonNode response = restClient.post()
					.uri("/chat/completions")
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
					.contentType(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()
					.body(JsonNode.class);
				String content = response == null ? null
					: response.path("choices").path(0).path("message").path("content").asString(null);
				if (!StringUtils.hasText(content)) {
					throw new AiCallException("Groq 응답에 내용이 없습니다.");
				}
				return content;
			} catch (RestClientException | AiCallException e) {
				last = e;
				// 예외 메시지에 요청 본문이 들어갈 수 있어 종류만 남긴다
				log.warn("Groq 호출 실패 ({}/{}): {}", attempt, MAX_ATTEMPTS, e.getClass().getSimpleName());
			}
		}
		throw new AiCallException("Groq 호출이 재시도 후에도 실패했습니다.", last);
	}
}
