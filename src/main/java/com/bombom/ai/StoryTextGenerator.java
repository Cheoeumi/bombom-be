package com.bombom.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.bombom.ai.TextAiClient.ChatMessage;
import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 문장 생성 흐름 (스펙 6-1): 프롬프트 조립 → AI 호출 → JSON 파싱 → 규칙 점검.
 * 점검에 걸리거나 JSON이 깨지면 1회만 다시 생성하고, 그래도 안 되면 AI_TEXT_FAILED.
 * DB 트랜잭션 밖에서 호출한다 (CLAUDE.md 5장).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StoryTextGenerator {

	private static final int MAX_GENERATIONS = 2;

	private final TextAiClient textAiClient;
	private final StoryPromptBuilder promptBuilder;
	private final StoryRuleChecker ruleChecker;
	private final AiProperties aiProperties;
	private final JsonMapper jsonMapper = JsonMapper.builder().build();

	public StoryDraft generate(StoryGenerationInput input) {
		List<ChatMessage> messages = new ArrayList<>(List.of(
			ChatMessage.system(promptBuilder.system()),
			ChatMessage.user(promptBuilder.user(input))));
		logRaw("문장 생성 프롬프트", messages.get(1).content());

		for (int attempt = 1; attempt <= MAX_GENERATIONS; attempt++) {
			String raw;
			try {
				raw = textAiClient.chat(List.copyOf(messages));
			} catch (AiCallException e) {
				log.warn("문장 생성 AI 호출 실패: {}", e.getMessage());
				throw new BusinessException(ErrorCode.AI_TEXT_FAILED);
			}
			logRaw("문장 생성 응답 " + attempt, raw);

			List<RuleViolation> violations;
			StoryDraft draft = parse(raw);
			if (draft == null) {
				violations = List.of(RuleViolation.story(RuleViolation.Rule.INVALID_CODE, "출력이 정해진 JSON 형식이 아닙니다."));
			} else {
				violations = ruleChecker.check(draft, input.ruleContext());
				if (violations.isEmpty()) {
					log.info("문장 생성 성공: attempt={}, pages={}", attempt, draft.pages().size());
					return draft;
				}
			}
			// 내용(아이 이름 등)이 들어갈 수 있어 규칙 이름과 쪽 번호만 남긴다
			log.info("문장 규칙 점검 불통과: attempt={}, rules={}", attempt,
				violations.stream().map(v -> v.rule() + (v.pageNo() == null ? "" : "@" + v.pageNo())).toList());
			messages.add(ChatMessage.assistant(raw));
			messages.add(ChatMessage.user(promptBuilder.retry(violations)));
		}
		throw new BusinessException(ErrorCode.AI_TEXT_FAILED);
	}

	/** 모델 답을 StoryDraft 로. 코드 값은 대문자로 맞춘다. 형식이 깨졌으면 null */
	StoryDraft parse(String raw) {
		if (raw == null) {
			return null;
		}
		int start = raw.indexOf('{');
		int end = raw.lastIndexOf('}');
		if (start < 0 || end <= start) {
			return null;
		}
		try {
			StoryDraft draft = jsonMapper.readValue(raw.substring(start, end + 1), StoryDraft.class);
			if (draft == null || draft.pages() == null || draft.pages().stream().anyMatch(page -> page == null)) {
				return null;
			}
			return new StoryDraft(draft.pages().stream()
				.map(page -> new StoryDraft.Page(
					strip(page.text()),
					upper(page.sentenceType()),
					strip(page.guideLine()),
					upper(page.sceneType()),
					strip(page.sceneDesc())))
				.toList());
		} catch (JacksonException e) {
			return null;
		}
	}

	private void logRaw(String label, String content) {
		if (aiProperties.logRaw()) {
			log.info("[AI 원문] {}\n{}", label, content);
		}
	}

	private static String strip(String value) {
		return value == null ? null : value.strip();
	}

	private static String upper(String value) {
		return value == null ? null : value.strip().toUpperCase(Locale.ROOT);
	}
}
