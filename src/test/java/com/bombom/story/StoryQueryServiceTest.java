package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.bombom.child.ChildService;
import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

/**
 * F-04 그림책 조회 — Service 단위 테스트
 */
@ExtendWith(MockitoExtension.class)
class StoryQueryServiceTest {

	private static final Long USER_ID = 1L;
	private static final Long OTHER_USER_ID = 2L;
	private static final Long CHILD_ID = 10L;
	private static final Long STORY_ID = 12L;

	@Mock
	StoryRepository storyRepository;

	@Mock
	StoryPageRepository storyPageRepository;

	@Mock
	ChildService childService;

	StoryQueryService storyQueryService;

	@BeforeEach
	void setUp() {
		// 소유자 확인은 실제 StoryOwnerChecker 로, 그 아래 ChildService 만 mock
		storyQueryService = new StoryQueryService(storyRepository, storyPageRepository,
			new StoryOwnerChecker(childService));
	}

	private static Story story() {
		Story story = new Story(CHILD_ID, "서준이의 치과 가는 날", PlaceType.DENTIST, "하늘치과", Companion.MOM,
			"충치가 생겨서 치료받으러 가요", null, List.of(), TextStatus.DONE);
		ReflectionTestUtils.setField(story, "id", STORY_ID);
		return story;
	}

	private static StoryPage page(int pageNo, SceneType sceneType, ImageStatus status, Long imageId) {
		StoryPage page = new StoryPage(STORY_ID, pageNo, pageNo + "쪽 문장", SentenceType.DESCRIPTIVE,
			pageNo + "쪽 한마디", sceneType, "scene " + pageNo);
		ReflectionTestUtils.setField(page, "imageStatus", status);
		ReflectionTestUtils.setField(page, "imageId", imageId);
		return page;
	}

	@Test
	void 내_이야기를_조회하면_스펙_4장_형식으로_쪽_상태와_imageUrl을_준다() {
		given(storyRepository.findById(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdOrderByPageNoAsc(STORY_ID)).willReturn(List.of(
			page(1, SceneType.ARRIVE, ImageStatus.DONE, 31L),
			page(2, SceneType.WAIT, ImageStatus.PENDING, null),
			page(3, SceneType.CHAIR, ImageStatus.FAILED, null)));

		StoryResponse response = storyQueryService.getStory(USER_ID, STORY_ID);

		verify(childService).getMyChild(USER_ID, CHILD_ID);
		assertThat(response.id()).isEqualTo(STORY_ID);
		assertThat(response.title()).isEqualTo("서준이의 치과 가는 날");
		assertThat(response.placeName()).isEqualTo("하늘치과");
		assertThat(response.companion()).isEqualTo(Companion.MOM);
		assertThat(response.visitStatus()).isEqualTo(VisitStatus.NOT_VISITED);
		assertThat(response.pages()).containsExactly(
			new StoryPageResponse(1, "1쪽 문장", SentenceType.DESCRIPTIVE, "1쪽 한마디", SceneType.ARRIVE,
				ImageStatus.DONE, "/api/images/31"),
			new StoryPageResponse(2, "2쪽 문장", SentenceType.DESCRIPTIVE, "2쪽 한마디", SceneType.WAIT,
				ImageStatus.PENDING, null),
			new StoryPageResponse(3, "3쪽 문장", SentenceType.DESCRIPTIVE, "3쪽 한마디", SceneType.CHAIR,
				ImageStatus.FAILED, null));
	}

	@Test
	void DONE이어도_image_id가_없으면_imageUrl은_null() {
		// images 행이 지워지면 image_id 는 ON DELETE SET NULL 로 비워진다
		given(storyRepository.findById(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdOrderByPageNoAsc(STORY_ID))
			.willReturn(List.of(page(1, SceneType.ARRIVE, ImageStatus.DONE, null)));

		StoryResponse response = storyQueryService.getStory(USER_ID, STORY_ID);

		assertThat(response.pages().get(0).imageUrl()).isNull();
	}

	@Test
	void 매_요청마다_쪽을_다시_읽어_그림이_완성되면_imageUrl이_채워진다() {
		given(storyRepository.findById(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdOrderByPageNoAsc(STORY_ID))
			.willReturn(List.of(page(1, SceneType.ARRIVE, ImageStatus.PENDING, null)))
			.willReturn(List.of(page(1, SceneType.ARRIVE, ImageStatus.DONE, 31L)));

		assertThat(storyQueryService.getStory(USER_ID, STORY_ID).pages().get(0).imageUrl()).isNull();
		assertThat(storyQueryService.getStory(USER_ID, STORY_ID).pages().get(0).imageUrl())
			.isEqualTo("/api/images/31");
	}

	@Test
	void 없는_이야기면_STORY_NOT_FOUND() {
		given(storyRepository.findById(STORY_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> storyQueryService.getStory(USER_ID, STORY_ID))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.STORY_NOT_FOUND);
		verify(storyPageRepository, never()).findByStoryIdOrderByPageNoAsc(STORY_ID);
	}

	@Test
	void 다른_사용자의_이야기면_FORBIDDEN이고_쪽을_읽지_않는다() {
		given(storyRepository.findById(STORY_ID)).willReturn(Optional.of(story()));
		given(childService.getMyChild(OTHER_USER_ID, CHILD_ID)).willThrow(new BusinessException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> storyQueryService.getStory(OTHER_USER_ID, STORY_ID))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
		verify(storyPageRepository, never()).findByStoryIdOrderByPageNoAsc(STORY_ID);
	}
}
