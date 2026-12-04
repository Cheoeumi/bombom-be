package com.bombom.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.bombom.story.Companion;
import com.bombom.story.PlaceType;
import com.bombom.story.SceneType;

class ScenePromptBuilderTest {

	private final ScenePromptBuilder builder = new ScenePromptBuilder();
	private static final String CHARACTER = "a 7-year-old Korean boy, short brown hair, yellow t-shirt, navy pants";

	@Test
	void 장면_설명이_맨_앞에_오고_주인공과_스타일_말풍선_금지가_들어간다() {
		String prompt = builder.build(CHARACTER, Companion.MOM, PlaceType.DENTIST, SceneType.ARRIVE, "the child sitting on a dental chair",
			false, false);

		assertThat(prompt.lines().findFirst()).hasValue("the child sitting on a dental chair");
		assertThat(prompt)
			.contains("The child: " + CHARACTER + ", calm and relaxed expression.")
			.contains("flat 2D cartoon illustration in a simple children's picture book style")
			.contains("no speech bubbles")
			.doesNotContain("reference place photos")
			.doesNotContain("first reference image")
			.doesNotContain("{{")
			.doesNotContain("\n\n");
	}

	@Test
	void 동행자가_없는_장면에는_동행자_설명을_넣지_않는다() {
		String prompt = builder.build(CHARACTER, Companion.MOM, PlaceType.DENTIST, SceneType.ARRIVE, "the child sitting alone on a dental chair",
			false, false);

		assertThat(prompt).doesNotContain("a Korean mother").doesNotContain("The mother");
	}

	@Test
	void 동행자가_있는_장면에는_생김새와_한_명만_그리라는_문장을_넣는다() {
		String prompt = builder.build(CHARACTER, Companion.MOM, PlaceType.DENTIST, SceneType.ARRIVE,
			"the child and the mother walk into the dental clinic", false, false);

		assertThat(prompt)
			.contains("The mother: a Korean mother with long brown hair, orange top.")
			.contains("Draw exactly one mother in the picture.")
			.contains("The mother is the child's parent, not a staff member");
	}

	@Test
	void 아빠와_가는_이야기는_아빠_단어로_찾는다() {
		assertThat(ScenePromptBuilder.companionInScene(Companion.DAD, "The Father holds the child's hand")).isTrue();
		assertThat(ScenePromptBuilder.companionInScene(Companion.DAD, "the mother waits outside")).isFalse();
		assertThat(ScenePromptBuilder.companionInScene(Companion.MOM, "the child and mom in the waiting room"))
			.isTrue();
		assertThat(ScenePromptBuilder.companionInScene(Companion.MOM, "a smiling hairdresser")).isFalse();
	}

	@Test
	void 장소_사진이_있으면_장소_참고_2쪽_이후면_일관성_문장이_붙는다() {
		String prompt = builder.build(CHARACTER, Companion.DAD, PlaceType.MART, SceneType.LINE_UP, "the father and the child at the counter", true,
			true);

		assertThat(prompt)
			.contains("The father: a Korean father with short black hair, blue shirt.")
			.contains("match the colors, furniture layout and atmosphere of the reference place photos")
			.contains("do not draw any real people from the photos")
			.contains("use the first reference image only to keep the same faces")
			.contains("do not copy its composition");
	}

	@Test
	void 직원이_일하는_장면은_동행자_대신_직원만_그린다() {
		String prompt = builder.build(CHARACTER, Companion.DAD, PlaceType.HAIR, SceneType.TOOL_SOUND,
			"a hairdresser cuts the child's hair with scissors while the father sits nearby and smiles", false, false);

		assertThat(prompt.lines().findFirst()).hasValue("a hairdresser cuts the child's hair with scissors");
		assertThat(prompt)
			.contains("The hairdresser: a young female hairdresser with a high ponytail, pink apron.")
			.contains("the only adult in the picture")
			.doesNotContain("The father:")
			.doesNotContain("a Korean father");
	}

	@Test
	void 직원이_일하는_장면인지는_장소와_장면_종류로_정한다() {
		assertThat(ScenePromptBuilder.staffWorkScene(PlaceType.DENTIST, SceneType.TOOL_SOUND)).isTrue();
		assertThat(ScenePromptBuilder.staffWorkScene(PlaceType.HAIR, SceneType.WASH_DRY)).isTrue();
		assertThat(ScenePromptBuilder.staffWorkScene(PlaceType.MART, SceneType.PAY)).isTrue();
		assertThat(ScenePromptBuilder.staffWorkScene(PlaceType.DENTIST, SceneType.WAIT)).isFalse();
		assertThat(ScenePromptBuilder.staffWorkScene(PlaceType.MART, SceneType.CHAIR)).isFalse();
		assertThat(ScenePromptBuilder.drawsCompanion(Companion.DAD, PlaceType.HAIR, SceneType.GOWN,
			"the father helps the child put on a cape")).isFalse();
		assertThat(ScenePromptBuilder.drawsCompanion(Companion.DAD, PlaceType.HAIR, SceneType.WAIT,
			"the father and the child wait on a sofa")).isTrue();
	}

	@Test
	void 장면_설명에서_동행자가_나오는_부분을_지운다() {
		assertThat(ScenePromptBuilder.withoutCompanion(Companion.DAD,
			"a female hairdresser cuts the child's hair while the father sits nearby and smiles"))
			.isEqualTo("a female hairdresser cuts the child's hair");
		assertThat(ScenePromptBuilder.withoutCompanion(Companion.DAD,
			"the father and the child sit on the dental chair, a dentist holds a small mirror"))
			.isEqualTo("the child sit on the dental chair, a dentist holds a small mirror");
		assertThat(ScenePromptBuilder.withoutCompanion(Companion.MOM,
			"The dentist checks the child's teeth. The mother holds the child's hand."))
			.isEqualTo("The dentist checks the child's teeth.");
		assertThat(ScenePromptBuilder.withoutCompanion(Companion.DAD,
			"the father stands behind the chair while the child gets a haircut with buzzing clippers"))
			.isEqualTo("the child gets a haircut with buzzing clippers");
		assertThat(ScenePromptBuilder.withoutCompanion(Companion.DAD,
			"the child lies on the dental chair and hears a buzzing tool; the father holds the child's hand"))
			.isEqualTo("the child lies on the dental chair and hears a buzzing tool");
		assertThat(ScenePromptBuilder.withoutCompanion(Companion.MOM, "the mother cuts the child's hair"))
			.isEqualTo("the child");
		assertThat(ScenePromptBuilder.withoutCompanion(Companion.MOM, "the child alone on a chair"))
			.isEqualTo("the child alone on a chair");
	}
}
