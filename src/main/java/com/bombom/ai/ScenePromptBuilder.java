package com.bombom.ai;

import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.bombom.story.Companion;

/**
 * 장면 그림 프롬프트 조립 (스펙 6-2). 아이 이름 등 개인정보는 넣지 않는다 (character_desc 는 성별·나이·옷차림만).
 * 동행자는 모든 쪽에 고정으로 넣지 않고, 장면 설명에 동행자가 나오는 쪽에만 생김새와 "한 명만"을 붙인다.
 */
@Component
public class ScenePromptBuilder {

	/** 장면 설명에 엄마·아빠(또는 부모)가 나오는지 찾는 패턴 */
	private static final Map<Companion, Pattern> COMPANION_WORDS = Map.of(
		Companion.MOM, Pattern.compile("\\b(mother|mom|mommy|mum|parent)s?\\b", Pattern.CASE_INSENSITIVE),
		Companion.DAD, Pattern.compile("\\b(father|dad|daddy|parent)s?\\b", Pattern.CASE_INSENSITIVE));

	private final String template = PromptTemplates.load("scene-prompt.txt");
	private final String companionTemplate = PromptTemplates.load("scene-companion.txt");
	private final String placeReference = PromptTemplates.load("scene-place-reference.txt");
	private final String consistency = PromptTemplates.load("scene-consistency.txt");

	/**
	 * @param characterDesc   children.character_desc
	 * @param companion       이번 이야기의 동행자
	 * @param sceneDesc       story_pages.scene_desc
	 * @param hasPlacePhotos  업로드 사진을 참고 이미지로 넣는지
	 * @param hasFirstPageRef 1쪽 그림을 참고 이미지로 넣는지 (2쪽 이후)
	 */
	public String build(String characterDesc, Companion companion, String sceneDesc, boolean hasPlacePhotos,
		boolean hasFirstPageRef) {
		boolean withCompanion = companionInScene(companion, sceneDesc);
		String companionLine = withCompanion
			? PromptTemplates.fill(companionTemplate, Map.of(
				"role", companion.getSceneRole(),
				"companionDesc", companion.getSceneDesc()))
			: "";
		String filled = PromptTemplates.fill(template, Map.of(
			"character", characterDesc,
			"companion", companionLine,
			"scene", sceneDesc,
			"placeReference", hasPlacePhotos ? placeReference : "",
			"consistency", hasFirstPageRef ? consistency : ""));
		return filled.lines().map(String::strip).filter(line -> !line.isEmpty()).collect(Collectors.joining("\n"));
	}

	/** 장면 설명에 이번 동행자(엄마·아빠, 또는 부모)가 나오는지 */
	public static boolean companionInScene(Companion companion, String sceneDesc) {
		return companion != null && sceneDesc != null && COMPANION_WORDS.get(companion).matcher(sceneDesc).find();
	}
}
