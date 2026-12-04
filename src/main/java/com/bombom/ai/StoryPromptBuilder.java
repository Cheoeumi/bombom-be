package com.bombom.ai;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.bombom.child.Fear;
import com.bombom.story.PlaceType;
import com.bombom.story.SceneType;

/**
 * 문장 생성 프롬프트 조립 (스펙 6-1 프롬프트 구성). 문장은 prompts/ 파일에 두고 여기서는 값만 채운다.
 */
@Component
public class StoryPromptBuilder {

	/** 장소 라벨 (스펙 3장 place_type) */
	static final Map<PlaceType, String> PLACE_LABELS = new EnumMap<>(Map.of(
		PlaceType.DENTIST, "치과",
		PlaceType.HAIR, "미용실",
		PlaceType.MART, "마트"));

	/** 장소별 기본 장면 순서 (스펙 6-1 "서버 상수", PRD 5장 지원 장소 표) */
	static final Map<PlaceType, String> PLACE_SCENE_ORDER = new EnumMap<>(Map.of(
		PlaceType.DENTIST, "도착(ARRIVE) → 대기실에서 기다리기(WAIT) → 이름 불림(CALLED) → 진료 의자에 앉기·의자 기울어짐(CHAIR)"
			+ " → 입 보기·기구 소리(TOOL_SOUND, LIGHT, TOUCH) → 끝(FINISH)",
		PlaceType.HAIR, "도착(ARRIVE) → 기다리기(WAIT) → 의자에 앉기(CHAIR) → 가운 두르기(GOWN)"
			+ " → 가위·바리캉 소리(TOOL_SOUND, TOUCH) → 머리 감기·드라이어(WASH_DRY) → 끝(FINISH)",
		PlaceType.MART, "입구 도착(ARRIVE) → 카트 고르기(CART) → 물건 고르기(PICK, CROWD)"
			+ " → 계산대 줄 서기(LINE_UP) → 계산(PAY) → 나가기(FINISH)"));

	/** 미리 알려 줄 것 라벨 (스펙 3장 fears) */
	static final Map<Fear, String> FEAR_LABELS = new EnumMap<>(Map.of(
		Fear.SOUND, "큰 소리",
		Fear.WAITING, "기다리기",
		Fear.TOUCH, "낯선 사람 손길",
		Fear.LIGHT, "밝은 불빛",
		Fear.SMELL, "낯선 냄새",
		Fear.CROWD, "사람 많은 곳",
		Fear.CHANGE, "순서가 바뀌는 것",
		Fear.UNKNOWN, "무슨 일이 일어날지 모름"));

	private final String systemPrompt;
	private final String userTemplate;
	private final String retryTemplate;
	private final String visitTemplate;

	public StoryPromptBuilder() {
		String forbidden = PromptTemplates.loadLines("forbidden-phrases.txt").stream()
			.map(phrase -> "- " + phrase)
			.collect(Collectors.joining("\n"));
		String scenes = Arrays.stream(SceneType.values()).map(Enum::name).collect(Collectors.joining(", "));
		this.systemPrompt = PromptTemplates.fill(PromptTemplates.load("story-system.txt"),
			Map.of("forbiddenPhrases", forbidden, "sceneTypes", scenes));
		this.userTemplate = PromptTemplates.load("story-user.txt");
		this.retryTemplate = PromptTemplates.load("story-retry.txt");
		this.visitTemplate = PromptTemplates.load("visit-reflection.txt");
	}

	public String system() {
		return systemPrompt;
	}

	public String user(StoryGenerationInput input) {
		return PromptTemplates.fill(userTemplate, Map.of(
			"childName", input.childName(),
			"childAge", String.valueOf(input.childAge()),
			"likes", orNone(input.likes()),
			"fears", input.fears().stream().map(FEAR_LABELS::get).collect(Collectors.joining(", ")),
			"placeLabel", PLACE_LABELS.get(input.placeType()),
			"placeName", orNone(input.placeName()),
			"companionLabel", input.companion().getLabel(),
			"reason", input.reason(),
			"placeNotes", orNone(input.placeNotes()),
			"placeSceneOrder", PLACE_SCENE_ORDER.get(input.placeType()))
		).replace("{{companionRole}}", input.companion().getSceneRole())
			.replace("{{recentVisits}}", recentVisits(input.recentVisits()));
	}

	public String retry(List<RuleViolation> violations) {
		String lines = violations.stream()
			.map(v -> "- " + (v.pageNo() == null ? "" : v.pageNo() + "쪽: ") + v.detail())
			.collect(Collectors.joining("\n"));
		return PromptTemplates.fill(retryTemplate, Map.of("violations", lines));
	}

	private String recentVisits(List<RecentVisit> visits) {
		if (visits == null || visits.isEmpty()) {
			return "없음";
		}
		String lines = visits.stream()
			.map(v -> "- %s / 오늘 어땠나요: %s / 잘한 점: %s / 힘들었던 점: %s".formatted(
				v.visitedOn(), v.feeling().getLabel(), orNone(v.wentWell()), orNone(v.hardPoints())))
			.collect(Collectors.joining("\n"));
		return PromptTemplates.fill(visitTemplate, Map.of("visits", lines));
	}

	private static String orNone(String value) {
		return StringUtils.hasText(value) ? value : "없음";
	}
}
