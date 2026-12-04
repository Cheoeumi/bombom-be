package com.bombom.ai;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.bombom.story.Companion;
import com.bombom.story.PlaceType;
import com.bombom.story.SceneType;

/**
 * 장면 그림 프롬프트 조립 (스펙 6-2). 아이 이름 등 개인정보는 넣지 않는다 (character_desc 는 성별·나이·옷차림만).
 * 동행자는 모든 쪽에 고정으로 넣지 않고, 장면 설명에 동행자가 나오는 쪽에만 생김새와 "한 명만"을 붙인다.
 * 직원이 일하는 장면(치료·머리 자르기·계산)에서는 보호자를 빼고 직원만 그린다 (#53).
 */
@Component
public class ScenePromptBuilder {

	/** 장면 설명에 엄마·아빠(또는 부모)가 나오는지 찾는 패턴 */
	private static final Map<Companion, Pattern> COMPANION_WORDS = Map.of(
		Companion.MOM, Pattern.compile("\\b(mother|mom|mommy|mum|parent)s?\\b", Pattern.CASE_INSENSITIVE),
		Companion.DAD, Pattern.compile("\\b(father|dad|daddy|parent)s?\\b", Pattern.CASE_INSENSITIVE));

	/** 장소별로 직원이 아이에게 일을 하는 장면 (스펙 6-2 [직원]) */
	private static final Map<PlaceType, Set<SceneType>> STAFF_WORK_SCENES = new EnumMap<>(Map.of(
		PlaceType.DENTIST, Set.of(SceneType.CHAIR, SceneType.TOOL_SOUND, SceneType.LIGHT, SceneType.TOUCH),
		PlaceType.HAIR, Set.of(SceneType.CHAIR, SceneType.GOWN, SceneType.TOOL_SOUND, SceneType.TOUCH,
			SceneType.WASH_DRY),
		PlaceType.MART, Set.of(SceneType.PAY)));

	/** 장면 설명에 쓰는 직원 이름 */
	private static final Map<PlaceType, String> STAFF_ROLES = new EnumMap<>(Map.of(
		PlaceType.DENTIST, "dentist",
		PlaceType.HAIR, "hairdresser",
		PlaceType.MART, "cashier"));

	/** 동행자를 가리키는 단어 (COMPANION_WORDS 와 같음) */
	private static final Map<Companion, String> COMPANION_ALTERNATIVES = Map.of(
		Companion.MOM, "mother|mom|mommy|mum|parent",
		Companion.DAD, "father|dad|daddy|parent");

	/** "while the father ...", "and the father ..." 처럼 동행자가 나오는 절 */
	private static final String COMPANION_CLAUSE =
		"\\s*,?\\s*\\b(while|as|and|with|next to|beside|near)\\s+(the|his|her|a)?\\s*(%s)s?\\b[^,;.]*";

	/** "the father and the child" 의 앞부분 */
	private static final String COMPANION_SUBJECT = "\\b(the|his|her|a)\\s+(%s)s?\\s+and\\s+";

	/** "the father stands behind the chair while ..." 처럼 동행자가 앞에 나오는 절 (뒤쪽 절은 남긴다) */
	private static final String COMPANION_LEADING =
		"^(the|his|her|a)?\\s*(%s)s?\\b[^,;.]*?(,|\\bwhile\\b|\\bas\\b|\\bwhen\\b)\\s*";

	private final String template = PromptTemplates.load("scene-prompt.txt");
	private final String companionTemplate = PromptTemplates.load("scene-companion.txt");
	private final String placeReference = PromptTemplates.load("scene-place-reference.txt");
	private final String consistency = PromptTemplates.load("scene-consistency.txt");
	private final String staffTemplate = PromptTemplates.load("scene-staff.txt");
	private final Map<String, String> staffDescs = PromptTemplates.loadLines("scene-staff-desc.txt").stream()
		.map(line -> line.split("=", 2))
		.collect(Collectors.toMap(parts -> parts[0].strip(), parts -> parts[1].strip()));

	/**
	 * @param characterDesc   children.character_desc
	 * @param companion       이번 이야기의 동행자
	 * @param placeType       이번 이야기의 장소 (직원이 일하는 장면인지 가릴 때 씀)
	 * @param sceneType       story_pages.scene_type
	 * @param sceneDesc       story_pages.scene_desc
	 * @param hasPlacePhotos  업로드 사진을 참고 이미지로 넣는지
	 * @param hasFirstPageRef 1쪽 그림을 참고 이미지로 넣는지 (2쪽 이후)
	 */
	public String build(String characterDesc, Companion companion, PlaceType placeType, SceneType sceneType,
		String sceneDesc, boolean hasPlacePhotos, boolean hasFirstPageRef) {
		boolean staffWork = staffWorkScene(placeType, sceneType);
		String scene = staffWork ? withoutCompanion(companion, sceneDesc) : sceneDesc;
		String companionLine = "";
		if (staffWork) {
			companionLine = PromptTemplates.fill(staffTemplate, Map.of(
				"staff", STAFF_ROLES.get(placeType),
				"staffDesc", staffDescs.getOrDefault(placeType + "_" + companion, STAFF_ROLES.get(placeType))));
		} else if (companionInScene(companion, sceneDesc)) {
			companionLine = PromptTemplates.fill(companionTemplate, Map.of(
				"role", companion.getSceneRole(),
				"companionDesc", companion.getSceneDesc()));
		}
		String filled = PromptTemplates.fill(template, Map.of(
			"character", characterDesc,
			"companion", companionLine,
			"scene", scene,
			"placeReference", hasPlacePhotos ? placeReference : "",
			"consistency", hasFirstPageRef ? consistency : ""));
		return filled.lines().map(String::strip).filter(line -> !line.isEmpty()).collect(Collectors.joining("\n"));
	}

	/** 이 쪽 그림에 동행자를 그리는지 (직원이 일하는 장면이 아니고, 장면 설명에 동행자가 나올 때) */
	public static boolean drawsCompanion(Companion companion, PlaceType placeType, SceneType sceneType,
		String sceneDesc) {
		return !staffWorkScene(placeType, sceneType) && companionInScene(companion, sceneDesc);
	}

	/** 직원이 아이에게 일을 하는 장면인지 (치과 의자·기구·불빛·손길, 미용실 의자·가운·가위·머리 감기, 마트 계산) */
	public static boolean staffWorkScene(PlaceType placeType, SceneType sceneType) {
		return placeType != null && sceneType != null
			&& STAFF_WORK_SCENES.getOrDefault(placeType, Set.of()).contains(sceneType);
	}

	/**
	 * 장면 설명에서 동행자가 나오는 부분을 지운다. "the father and the child", "while the father ...",
	 * "the father ... while ..." 의 동행자 부분을 지우고, 그래도 동행자가 남은 문장은 통째로 뺀다.
	 * 모두 빠지면 "the child" 만 남긴다.
	 */
	static String withoutCompanion(Companion companion, String sceneDesc) {
		if (!companionInScene(companion, sceneDesc)) {
			return sceneDesc;
		}
		String words = COMPANION_ALTERNATIVES.get(companion);
		Pattern clause = Pattern.compile(COMPANION_CLAUSE.formatted(words), Pattern.CASE_INSENSITIVE);
		Pattern subject = Pattern.compile(COMPANION_SUBJECT.formatted(words), Pattern.CASE_INSENSITIVE);
		Pattern leading = Pattern.compile(COMPANION_LEADING.formatted(words), Pattern.CASE_INSENSITIVE);
		String kept = Arrays.stream(sceneDesc.split("(?<=[.;!])\\s+"))
			.map(sentence -> subject.matcher(sentence.strip()).replaceAll(""))
			.map(sentence -> clause.matcher(sentence).replaceAll(""))
			.map(sentence -> leading.matcher(sentence).replaceFirst(""))
			.map(sentence -> sentence.replaceAll("[\\s,;]+$", "").strip())
			.filter(sentence -> !sentence.isEmpty() && !companionInScene(companion, sentence))
			.collect(Collectors.joining(" "));
		return kept.isEmpty() ? "the child" : kept;
	}

	/** 장면 설명에 이번 동행자(엄마·아빠, 또는 부모)가 나오는지 */
	public static boolean companionInScene(Companion companion, String sceneDesc) {
		return companion != null && sceneDesc != null && COMPANION_WORDS.get(companion).matcher(sceneDesc).find();
	}
}
