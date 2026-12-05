package com.bombom.ai;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Groq 문장 생성 (OpenAI 호환 chat completions). 타임아웃 20초, 실패하면 1회만 재시도 (CLAUDE.md 5장).
 * JSON 모드(response_format)로 JSON 하나만 받는다.
 * 429(1분 사용량 초과)면 Groq가 알려 주는 retry-after만큼(최대 10초) 기다렸다 재시도한다 (#72).
 */
@Slf4j
@Component
public class GroqClient implements TextAiClient {

	private static final int MAX_ATTEMPTS = 2;
	static final Duration DEFAULT_RETRY_DELAY = Duration.ofSeconds(3);
	static final Duration MAX_RETRY_DELAY = Duration.ofSeconds(10);
	private static final JsonMapper ERROR_READER = JsonMapper.builder().build();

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
			} catch (RestClientResponseException e) {
				last = e;
				boolean rateLimited = e.getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value();
				// 오류 본문에는 생성한 문장이 들어갈 수 있어, 사용량 초과(429)일 때만 Groq 메시지를 남긴다
				log.warn("Groq 호출 실패 ({}/{}): status={}{}", attempt, MAX_ATTEMPTS, e.getStatusCode().value(),
					rateLimited ? ", message=" + errorMessage(e.getResponseBodyAsString()) : "");
				if (rateLimited && attempt < MAX_ATTEMPTS) {
					waitBeforeRetry(retryDelay(e.getResponseHeaders()));
				}
			} catch (RestClientException | AiCallException e) {
				last = e;
				// 예외 메시지에 요청 본문이 들어갈 수 있어 종류만 남긴다
				log.warn("Groq 호출 실패 ({}/{}): {}", attempt, MAX_ATTEMPTS, e.getClass().getSimpleName());
			}
		}
		throw new AiCallException("Groq 호출이 재시도 후에도 실패했습니다.", last);
	}

	/** retry-after(초)만큼 기다린다. 없거나 읽을 수 없으면 3초, 길어도 10초까지만 기다린다. */
	static Duration retryDelay(HttpHeaders headers) {
		String value = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
		if (!StringUtils.hasText(value)) {
			return DEFAULT_RETRY_DELAY;
		}
		try {
			long millis = (long) Math.ceil(Double.parseDouble(value.trim()) * 1000);
			if (millis <= 0) {
				return DEFAULT_RETRY_DELAY;
			}
			Duration delay = Duration.ofMillis(millis);
			return delay.compareTo(MAX_RETRY_DELAY) > 0 ? MAX_RETRY_DELAY : delay;
		} catch (NumberFormatException e) {
			return DEFAULT_RETRY_DELAY;
		}
	}

	/** Groq 오류 본문의 error.message만 300자까지 꺼낸다. 읽을 수 없으면 빈 문자열. */
	static String errorMessage(String body) {
		if (!StringUtils.hasText(body)) {
			return "";
		}
		try {
			String message = ERROR_READER.readTree(body).path("error").path("message").asString("");
			return message.length() > 300 ? message.substring(0, 300) : message;
		} catch (JacksonException e) {
			return "";
		}
	}

	void waitBeforeRetry(Duration delay) {
		try {
			Thread.sleep(delay.toMillis());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
