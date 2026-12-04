package com.bombom.ai;

import java.util.Base64;
import java.util.List;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cloudflare Workers AI 장면 그림 생성 (스펙 6-2, FLUX.2 klein).
 * POST /accounts/{CF_ACCOUNT_ID}/ai/run/{model}, multipart: prompt, input_image_0~3, width, height.
 * 타임아웃 60초, 실패하면 1회만 재시도 (CLAUDE.md 5장).
 * 응답이 이미지 바이트이면 그대로, JSON 이면 result.image(base64)를 꺼낸다.
 */
@Slf4j
@Component
public class CloudflareImageClient implements ImageAiClient {

	private static final int MAX_ATTEMPTS = 2;
	private static final int MAX_REFERENCES = 4;

	private final AiProperties.Cloudflare properties;
	private final RestClient restClient;
	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public CloudflareImageClient(AiProperties aiProperties) {
		this.properties = aiProperties.cloudflare();
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(properties.timeout());
		factory.setReadTimeout(properties.timeout());
		this.restClient = RestClient.builder()
			.baseUrl(properties.baseUrl())
			.requestFactory(factory)
			.build();
	}

	@Override
	public byte[] generate(String prompt, List<byte[]> referenceImages) {
		if (!StringUtils.hasText(properties.accountId()) || !StringUtils.hasText(properties.apiToken())) {
			throw new AiCallException("CF_ACCOUNT_ID 또는 CF_API_TOKEN 이 설정되지 않았습니다.");
		}
		MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
		form.add("prompt", prompt);
		form.add("width", String.valueOf(properties.width()));
		form.add("height", String.valueOf(properties.height()));
		List<byte[]> references = referenceImages.stream().limit(MAX_REFERENCES).toList();
		for (int i = 0; i < references.size(); i++) {
			String name = "input_image_" + i;
			form.add(name, new ByteArrayResource(references.get(i)) {
				@Override
				public String getFilename() {
					return name + ".jpg";
				}
			});
		}

		RuntimeException last = null;
		for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
			try {
				ResponseEntity<byte[]> response = restClient.post()
					.uri("/accounts/{accountId}/ai/run/{model}", properties.accountId(), properties.model())
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiToken())
					.contentType(MediaType.MULTIPART_FORM_DATA)
					.body(form)
					.retrieve()
					.toEntity(byte[].class);
				return extractImage(response);
			} catch (RestClientException | AiCallException e) {
				last = e;
				log.warn("Cloudflare 그림 생성 실패 ({}/{}): {}", attempt, MAX_ATTEMPTS, e.getClass().getSimpleName());
			}
		}
		throw new AiCallException("Cloudflare 그림 생성이 재시도 후에도 실패했습니다.", last);
	}

	private byte[] extractImage(ResponseEntity<byte[]> response) {
		byte[] body = response.getBody();
		if (body == null || body.length == 0) {
			throw new AiCallException("Cloudflare 응답이 비어 있습니다.");
		}
		MediaType type = response.getHeaders().getContentType();
		if (type != null && "image".equals(type.getType())) {
			return body;
		}
		try {
			JsonNode json = jsonMapper.readTree(body);
			String base64 = json.path("result").path("image").asString(null);
			if (!StringUtils.hasText(base64)) {
				throw new AiCallException("Cloudflare 응답에 이미지가 없습니다.");
			}
			return Base64.getDecoder().decode(base64);
		} catch (JacksonException | IllegalArgumentException e) {
			throw new AiCallException("Cloudflare 응답을 읽지 못했습니다.", e);
		}
	}
}
