package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StoryTitlesTest {

	@Test
	void 이름에_받침이_있으면_이를_붙인다() {
		assertThat(StoryTitles.of("서준", PlaceType.DENTIST)).isEqualTo("서준이의 치과 가는 날");
	}

	@Test
	void 이름에_받침이_없으면_그대로_쓴다() {
		assertThat(StoryTitles.of("민지", PlaceType.HAIR)).isEqualTo("민지의 미용실 가는 날");
		assertThat(StoryTitles.of("하루", PlaceType.MART)).isEqualTo("하루의 마트 가는 날");
	}

	@Test
	void 한글이_아닌_이름은_그대로_쓴다() {
		assertThat(StoryTitles.callName("Leo")).isEqualTo("Leo");
	}
}
