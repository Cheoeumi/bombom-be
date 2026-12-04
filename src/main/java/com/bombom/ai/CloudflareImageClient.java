package com.bombom.ai;

import java.net.URI;
import java.util.ArrayList;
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
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.DefaultUriBuilderFactory;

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
	/** 참고 이미지 긴 변의 최대 길이. 모델 제한(512x512 미만)보다 조금 작게 둔다 */
	static final int REFERENCE_MAX_SIDE = 500;
	private static final int MAX_LOGGED_BODY = 300;

	private final AiProperties.Cloudflare properties;
	private final RestClient restClient;
	private final URI requestUri;
	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public CloudflareImageClient(AiProperties aiProperties) {
		this.properties = aiProperties.cloudflare();
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(properties.timeout());
		factory.setReadTimeout(properties.timeout());
		this.restClient = RestClient.builder()
			.requestFactory(factory)
			.build();
		this.requestUri = buildRequestUri(properties.baseUrl(), properties.accountId(), properties.model());
	}

	/**
	 * 모델 이름(@cf/black-forest-labs/flux-2-klein-4b)의 '/'는 경로 구분자로 그대로 둬야 한다.
	 * URI 템플릿 변수로 넣으면 '%2F'로 인코딩되어 Cloudflare가 400 "No route for that URI"를 준다 (#40).
	 */
	static URI buildRequestUri(String baseUrl, String accountId, String model) {
		return new DefaultUriBuilderFactory(baseUrl).builder()
			.path("/accounts/{accountId}/ai/run/")
			.path(model)
			.build(accountId);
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
		List<byte[]> references = prepareReferences(referenceImages);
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
					.uri(requestUri)
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiToken())
					.contentType(MediaType.MULTIPART_FORM_DATA)
					.body(form)
					.retrieve()
					.toEntity(byte[].class);
				return extractImage(response);
			} catch (RestClientResponseException e) {
				last = e;
				// Cloudflare 오류 본문에는 오류 코드·설명만 들어 있다 (프롬프트·사진은 없음)
				log.warn("Cloudflare 그림 생성 실패 ({}/{}): status={}, body={}", attempt, MAX_ATTEMPTS,
					e.getStatusCode().value(), abbreviate(e.getResponseBodyAsString()));
			} catch (RestClientException | AiCallException e) {
				last = e;
				log.warn("Cloudflare 그림 생성 실패 ({}/{}): {}", attempt, MAX_ATTEMPTS, e.getClass().getSimpleName());
			}
		}
		throw new AiCallException("Cloudflare 그림 생성이 재시도 후에도 실패했습니다.", last);
	}

	/**
	 * FLUX.2 klein 은 입력 이미지가 512x512보다 작아야 한다. 업로드 사진은 원본 크기·형식(jpg·png)으로
	 * 저장돼 있으므로, 긴 변을 {@link #REFERENCE_MAX_SIDE} 이하로 줄이고 JPEG로 바꿔서 보낸다.
	 * 읽을 수 없는 그림은 참고 이미지에서 빼고 나머지로 생성한다.
	 */
	static List<byte[]> prepareReferences(List<byte[]> referenceImages) {
		List<byte[]> prepared = new ArrayList<>();
		for (byte[] image : referenceImages) {
			if (prepared.size() == MAX_REFERENCES) {
				break;
			}
			try {
				prepared.add(JpegConverter.toJpeg(image, REFERENCE_MAX_SIDE));
			} catch (AiCallException e) {
				log.warn("참고 이미지를 읽지 못해 빼고 생성합니다: {}", e.getMessage());
			}
		}
		return prepared;
	}

	private static String abbreviate(String body) {
		if (body == null) {
			return "";
		}
		String oneLine = body.replaceAll("\\s+", " ").trim();
		return oneLine.length() <= MAX_LOGGED_BODY ? oneLine : oneLine.substring(0, MAX_LOGGED_BODY) + "…";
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
