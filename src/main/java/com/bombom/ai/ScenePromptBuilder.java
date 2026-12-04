package com.bombom.ai;

import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/**
 * 장면 그림 프롬프트 조립 (스펙 6-2). 아이 이름 등 개인정보는 넣지 않는다 (character_desc 는 성별·나이·옷차림만).
 */
@Component
public class ScenePromptBuilder {

	private final String template = PromptTemplates.load("scene-prompt.txt");
	private final String placeReference = PromptTemplates.load("scene-place-reference.txt");
	private final String consistency = PromptTemplates.load("scene-consistency.txt");

	/**
	 * @param characterDesc   children.character_desc
	 * @param companionDesc   동행자 고정 설명
	 * @param sceneDesc       story_pages.scene_desc
	 * @param hasPlacePhotos  업로드 사진을 참고 이미지로 넣는지
	 * @param hasFirstPageRef 1쪽 그림을 참고 이미지로 넣는지 (2쪽 이후)
	 */
	public String build(String characterDesc, String companionDesc, String sceneDesc, boolean hasPlacePhotos,
		boolean hasFirstPageRef) {
		String filled = PromptTemplates.fill(template, Map.of(
			"character", characterDesc,
			"companion", companionDesc,
			"scene", sceneDesc,
			"placeReference", hasPlacePhotos ? placeReference : "",
			"consistency", hasFirstPageRef ? consistency : ""));
		return filled.lines().map(String::strip).filter(line -> !line.isEmpty()).collect(Collectors.joining("\n"));
	}
}
