package com.bombom.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.bombom.story.Companion;

class ScenePromptBuilderTest {

	private final ScenePromptBuilder builder = new ScenePromptBuilder();
	private static final String CHARACTER = "a 7-year-old Korean boy, short brown hair, yellow t-shirt, navy pants";

	@Test
	void 고정_스타일_주인공_동행자_장면이_들어간다() {
		String prompt = builder.build(CHARACTER, Companion.MOM.getSceneDesc(), "the child sitting on a dental chair",
			false, false);

		assertThat(prompt)
			.contains("soft hand-drawn children's picture book illustration")
			.contains(CHARACTER + ", calm and relaxed expression")
			.contains("a Korean mother with long brown hair, orange top")
			.contains("the child sitting on a dental chair")
			.doesNotContain("reference place photos")
			.doesNotContain("first reference image")
			.doesNotContain("{{")
			.doesNotContain("\n\n");
	}

	@Test
	void 장소_사진이_있으면_장소_참고_2쪽_이후면_일관성_문장이_붙는다() {
		String prompt = builder.build(CHARACTER, Companion.DAD.getSceneDesc(), "scene", true, true);

		assertThat(prompt)
			.contains("a Korean father with short black hair, blue shirt")
			.contains("match the colors, furniture layout and atmosphere of the reference place photos")
			.contains("do not draw any real people from the photos")
			.contains("keep the same characters and drawing style as the first reference image");
	}
}
