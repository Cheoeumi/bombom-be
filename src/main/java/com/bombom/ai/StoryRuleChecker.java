package com.bombom.ai;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.bombom.ai.RuleViolation.Rule;
import com.bombom.child.Fear;
import com.bombom.story.PlaceType;
import com.bombom.story.SceneType;
import com.bombom.story.SentenceType;

/**
 * 문장 생성 결과를 스펙 6-1 규칙으로 점검한다. 걸린 항목이 하나라도 있으면 저장하지 않고 다시 생성한다.
 */
@Component
public class StoryRuleChecker {

	static final int MIN_PAGES = 5;
	static final int MAX_PAGES = 8;
	static final int MAX_SENTENCES_PER_PAGE = 3;
	static final int MAX_SENTENCE_LENGTH = 40;
	static final int MAX_GUIDE_LINE_LENGTH = 30;
	static final int MIN_NAME_PAGES = 2;

	/** 문장 끝: 마침표·물음표·느낌표(연속 허용) 뒤 공백 또는 끝 */
	private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.?!])\\s+");

	/**
	 * 장소별로, 미리 알려 줄 것을 미리 보여 줄 장면 (스펙 6-1 매핑 + PRD 5장 '주로 걱정되는 점').
	 * 여기 없는 조합(예: 마트 + SMELL)은 그 장소와 관련 없는 것으로 보고 점검하지 않는다.
	 */
	static final Map<PlaceType, Map<Fear, Set<SceneType>>> FEAR_SCENES = new EnumMap<>(Map.of(
		PlaceType.DENTIST, new EnumMap<>(Map.of(
			Fear.SOUND, Set.of(SceneType.TOOL_SOUND),
			Fear.WAITING, Set.of(SceneType.WAIT),
			Fear.LIGHT, Set.of(SceneType.LIGHT),
			Fear.TOUCH, Set.of(SceneType.TOUCH))),
		PlaceType.HAIR, new EnumMap<>(Map.of(
			Fear.SOUND, Set.of(SceneType.TOOL_SOUND, SceneType.WASH_DRY),
			Fear.WAITING, Set.of(SceneType.WAIT),
			Fear.TOUCH, Set.of(SceneType.TOUCH, SceneType.GOWN, SceneType.WASH_DRY))),
		PlaceType.MART, new EnumMap<>(Map.of(
			Fear.WAITING, Set.of(SceneType.LINE_UP),
			Fear.CROWD, Set.of(SceneType.CROWD)))));

	private final List<String> forbiddenPhrases;

	public StoryRuleChecker() {
		this(loadForbiddenPhrases());
	}

	StoryRuleChecker(List<String> forbiddenPhrases) {
		this.forbiddenPhrases = List.copyOf(forbiddenPhrases);
	}

	public List<RuleViolation> check(StoryDraft draft, StoryRuleContext context) {
		List<RuleViolation> violations = new ArrayList<>();
		List<StoryDraft.Page> pages = draft == null || draft.pages() == null ? List.of() : draft.pages();

		if (pages.size() < MIN_PAGES || pages.size() > MAX_PAGES) {
			violations.add(RuleViolation.story(Rule.PAGE_COUNT,
				"쪽 수는 %d~%d쪽이어야 하는데 %d쪽입니다.".formatted(MIN_PAGES, MAX_PAGES, pages.size())));
		}

		for (int i = 0; i < pages.size(); i++) {
			checkPage(pages.get(i), i + 1, violations);
		}

		checkChildName(pages, context.childName(), violations);
		checkCompanion(pages, context, violations);
		checkFearScenes(pages, context, violations);

		if (!pages.isEmpty() && !SceneType.FINISH.name().equals(pages.get(pages.size() - 1).sceneType())) {
			violations.add(RuleViolation.page(Rule.LAST_PAGE_FINISH, pages.size(), "마지막 쪽의 장면은 FINISH여야 합니다."));
		}
		return violations;
	}

	private void checkPage(StoryDraft.Page page, int pageNo, List<RuleViolation> violations) {
		List<String> sentences = splitSentences(page.text());
		if (sentences.isEmpty() || sentences.size() > MAX_SENTENCES_PER_PAGE) {
			violations.add(RuleViolation.page(Rule.SENTENCE_COUNT, pageNo,
				"본문은 1~%d문장이어야 하는데 %d문장입니다.".formatted(MAX_SENTENCES_PER_PAGE, sentences.size())));
		}
		for (String sentence : sentences) {
			if (sentence.length() > MAX_SENTENCE_LENGTH) {
				violations.add(RuleViolation.page(Rule.SENTENCE_LENGTH, pageNo,
					"문장은 %d자 이하여야 합니다: \"%s\"".formatted(MAX_SENTENCE_LENGTH, sentence)));
			}
		}

		List<String> guideSentences = splitSentences(page.guideLine());
		if (guideSentences.size() != 1 || page.guideLine().strip().length() > MAX_GUIDE_LINE_LENGTH) {
			violations.add(RuleViolation.page(Rule.GUIDE_LINE, pageNo,
				"처음이 한마디는 %d자 이하 1문장이어야 합니다.".formatted(MAX_GUIDE_LINE_LENGTH)));
		}

		for (String phrase : forbiddenPhrases) {
			if (contains(page.text(), phrase) || contains(page.guideLine(), phrase)) {
				violations.add(RuleViolation.page(Rule.FORBIDDEN_PHRASE, pageNo, "금지 표현 \"%s\"가 들어 있습니다.".formatted(phrase)));
			}
		}

		if (!isValid(SentenceType.class, page.sentenceType())) {
			violations.add(RuleViolation.page(Rule.INVALID_CODE, pageNo, "알 수 없는 sentenceType: " + page.sentenceType()));
		}
		if (!isValid(SceneType.class, page.sceneType())) {
			violations.add(RuleViolation.page(Rule.INVALID_CODE, pageNo, "알 수 없는 sceneType: " + page.sceneType()));
		}
	}

	private void checkChildName(List<StoryDraft.Page> pages, String childName, List<RuleViolation> violations) {
		long namedPages = pages.stream().filter(page -> contains(page.text(), childName)).count();
		if (namedPages < MIN_NAME_PAGES) {
			violations.add(RuleViolation.story(Rule.CHILD_NAME,
				"아이 이름이 %d개 쪽 이상에 나와야 하는데 %d개 쪽입니다.".formatted(MIN_NAME_PAGES, namedPages)));
		}
	}

	private void checkCompanion(List<StoryDraft.Page> pages, StoryRuleContext context, List<RuleViolation> violations) {
		String label = context.companion().getLabel();
		if (pages.stream().noneMatch(page -> contains(page.text(), label))) {
			violations.add(RuleViolation.story(Rule.COMPANION, "동행자(%s)가 본문에 한 번도 나오지 않습니다.".formatted(label)));
		}
	}

	private void checkFearScenes(List<StoryDraft.Page> pages, StoryRuleContext context, List<RuleViolation> violations) {
		Map<Fear, Set<SceneType>> mapping = FEAR_SCENES.getOrDefault(context.placeType(), Map.of());
		Set<String> scenes = pages.stream().map(StoryDraft.Page::sceneType).collect(java.util.stream.Collectors.toSet());
		for (Fear fear : context.fears()) {
			Set<SceneType> required = mapping.get(fear);
			if (required == null) {
				continue;
			}
			boolean covered = required.stream().anyMatch(scene -> scenes.contains(scene.name()));
			if (!covered) {
				violations.add(RuleViolation.story(Rule.FEAR_SCENE,
					"미리 알려 줄 것 %s를 보여 줄 장면(%s)이 없습니다.".formatted(fear, required)));
			}
		}
	}

	/** 마침표·물음표·느낌표 기준으로 문장을 나눈다. 빈 값이면 빈 목록. */
	static List<String> splitSentences(String text) {
		if (text == null || text.isBlank()) {
			return List.of();
		}
		return Arrays.stream(SENTENCE_END.split(text.strip()))
			.map(String::strip)
			.filter(sentence -> !sentence.isEmpty())
			.toList();
	}

	private static boolean contains(String text, String keyword) {
		return text != null && keyword != null && !keyword.isBlank() && text.contains(keyword);
	}

	private static <E extends Enum<E>> boolean isValid(Class<E> type, String value) {
		if (value == null) {
			return false;
		}
		return Arrays.stream(type.getEnumConstants()).anyMatch(constant -> constant.name().equals(value));
	}

	private static List<String> loadForbiddenPhrases() {
		try (InputStream in = new ClassPathResource("prompts/forbidden-phrases.txt").getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
				.map(String::strip)
				.filter(line -> !line.isEmpty() && !line.startsWith("#"))
				.toList();
		} catch (IOException e) {
			throw new IllegalStateException("금지 표현 파일을 읽지 못했습니다.", e);
		}
	}
}
