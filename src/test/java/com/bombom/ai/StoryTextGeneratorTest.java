package com.bombom.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.bombom.ai.TextAiClient.ChatMessage;
import com.bombom.child.Fear;
import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;
import com.bombom.story.Companion;
import com.bombom.story.PlaceType;
import com.bombom.visit.Feeling;

class StoryTextGeneratorTest {

	private final TextAiClient client = mock(TextAiClient.class);
	private final StoryTextGenerator generator = new StoryTextGenerator(client, new StoryPromptBuilder(),
		new StoryRuleChecker(), new AiProperties(false, null, null));

	private static StoryGenerationInput input(List<RecentVisit> visits) {
		return new StoryGenerationInput("서준", 7, "지하철 책", List.of(Fear.SOUND), PlaceType.DENTIST, "하늘치과",
			Companion.MOM, "충치 치료", "대기실에 작은 TV가 있어요", visits);
	}

	@Test
	void 규칙을_통과하면_한_번에_돌려준다() {
		when(client.chat(anyList())).thenReturn(StoryAiFixtures.VALID_DENTIST_JSON);

		StoryDraft draft = generator.generate(input(List.of()));

		assertThat(draft.pages()).hasSize(5);
		assertThat(draft.pages().get(4).sceneType()).isEqualTo("FINISH");
		verify(client, times(1)).chat(anyList());
	}

	@Test
	void 규칙에_걸리면_어긴_규칙을_알려_주고_한_번_다시_만든다() {
		when(client.chat(anyList())).thenReturn(StoryAiFixtures.INVALID_JSON, StoryAiFixtures.VALID_DENTIST_JSON);

		StoryDraft draft = generator.generate(input(List.of()));

		assertThat(draft.pages()).hasSize(5);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<ChatMessage>> captor = ArgumentCaptor.forClass(List.class);
		verify(client, times(2)).chat(captor.capture());
		List<ChatMessage> retry = captor.getAllValues().get(1);
		assertThat(retry).hasSize(4);
		assertThat(retry.get(2).role()).isEqualTo("assistant");
		assertThat(retry.get(3).content()).contains("FINISH").contains("안 아파");
	}

	@Test
	void 두_번_모두_규칙에_걸리면_AI_TEXT_FAILED() {
		when(client.chat(anyList())).thenReturn(StoryAiFixtures.INVALID_JSON);

		assertThatThrownBy(() -> generator.generate(input(List.of())))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(ErrorCode.AI_TEXT_FAILED);
		verify(client, times(2)).chat(anyList());
	}

	@Test
	void AI_호출이_실패하면_AI_TEXT_FAILED() {
		when(client.chat(anyList())).thenThrow(new AiCallException("timeout"));

		assertThatThrownBy(() -> generator.generate(input(List.of())))
			.isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(ErrorCode.AI_TEXT_FAILED);
	}

	@Test
	void JSON이_아니면_다시_만들고_코드_블록과_소문자_코드는_받아준다() {
		String fenced = "```json\n" + StoryAiFixtures.VALID_DENTIST_JSON.replace("\"FINISH\"", "\"finish\"") + "\n```";
		when(client.chat(anyList())).thenReturn("죄송해요, 다시 쓸게요", fenced);

		StoryDraft draft = generator.generate(input(List.of()));

		assertThat(draft.pages().get(4).sceneType()).isEqualTo("FINISH");
		verify(client, times(2)).chat(anyList());
	}

	@Test
	void 프롬프트에_아이_정보와_지난번_기록이_들어간다() {
		when(client.chat(anyList())).thenReturn(StoryAiFixtures.VALID_DENTIST_JSON);
		RecentVisit visit = new RecentVisit(LocalDate.of(2026, 12, 1), Feeling.VERY_HARD, "책을 보며 기다렸어요",
			"드릴 소리에 울먹였어요");

		generator.generate(input(List.of(visit)));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<ChatMessage>> captor = ArgumentCaptor.forClass(List.class);
		verify(client).chat(captor.capture());
		String system = captor.getValue().get(0).content();
		String user = captor.getValue().get(1).content();
		assertThat(system).contains("주사").contains("TOOL_SOUND").doesNotContain("{{");
		assertThat(user).contains("서준", "7살", "지하철 책", "큰 소리", "치과", "하늘치과", "엄마", "충치 치료",
			"많이 힘들었어요", "드릴 소리에 울먹였어요", "앞쪽에서 미리").doesNotContain("{{");
	}

	@Test
	void 지난번_기록이_없으면_없음으로_보낸다() {
		when(client.chat(anyList())).thenReturn(StoryAiFixtures.VALID_DENTIST_JSON);

		generator.generate(input(List.of()));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<ChatMessage>> captor = ArgumentCaptor.forClass(List.class);
		verify(client).chat(captor.capture());
		assertThat(captor.getValue().get(1).content()).contains("[지난번 기록]\n없음");
	}
}
