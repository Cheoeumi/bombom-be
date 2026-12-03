package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.bombom.child.CharacterDescriber;
import com.bombom.child.Child;
import com.bombom.child.ChildResponse;
import com.bombom.child.ChildService;
import com.bombom.child.Fear;
import com.bombom.child.Gender;
import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

/**
 * F-06 홈 (아이의 책장) — Service 단위 테스트
 */
@ExtendWith(MockitoExtension.class)
class HomeServiceTest {

	private static final Long USER_ID = 1L;
	private static final Long OTHER_USER_ID = 2L;
	private static final Long CHILD_ID = 10L;

	@Mock
	ChildService childService;

	@Mock
	StoryRepository storyRepository;

	@Mock
	StoryPageRepository storyPageRepository;

	HomeService homeService;

	@BeforeEach
	void setUp() {
		homeService = new HomeService(childService, storyRepository, storyPageRepository);
	}

	private static Child child() {
		Child child = new Child(USER_ID, "서준", 7, Gender.BOY, "지하철, 공룡 책", List.of(Fear.SOUND, Fear.WAITING),
			CharacterDescriber.describe(Gender.BOY, 7));
		ReflectionTestUtils.setField(child, "id", CHILD_ID);
		return child;
	}

	private static Story story(Long id, PlaceType placeType, Companion companion, String createdAt) {
		Story story = new Story(CHILD_ID, "서준이의 이야기 " + id, placeType, "하늘치과", companion,
			"충치가 생겨서 치료받으러 가요", null, List.of(), TextStatus.DONE);
		ReflectionTestUtils.setField(story, "id", id);
		ReflectionTestUtils.setField(story, "createdAt", Instant.parse(createdAt));
		return story;
	}

	@Test
	void 아이가_없으면_child_null과_빈_목록을_주고_이야기를_조회하지_않는다() {
		given(childService.findFirstChild(USER_ID)).willReturn(Optional.empty());

		HomeResponse response = homeService.getHome(USER_ID, null);

		assertThat(response.child()).isNull();
		assertThat(response.stories()).isEmpty();
		verify(storyRepository, never()).findByChildIdOrderByCreatedAtDescIdDesc(any());
	}

	@Test
	void childId를_생략하면_첫_번째_아이와_이야기를_저장소가_준_최신순_그대로_준다() {
		given(childService.findFirstChild(USER_ID)).willReturn(Optional.of(child()));
		given(storyRepository.findByChildIdOrderByCreatedAtDescIdDesc(CHILD_ID)).willReturn(List.of(
			story(13L, PlaceType.HAIR, Companion.DAD, "2026-12-04T01:00:00Z"),
			story(12L, PlaceType.DENTIST, Companion.MOM, "2026-12-03T01:00:00Z")));
		given(storyPageRepository.countByStoryIds(List.of(13L, 12L))).willReturn(List.of(
			new StoryPageCount(12L, 5L), new StoryPageCount(13L, 6L)));
		given(storyPageRepository.findCoverImagesByStoryIds(List.of(13L, 12L)))
			.willReturn(List.of(new StoryCoverImage(12L, 31L)));

		HomeResponse response = homeService.getHome(USER_ID, null);

		assertThat(response.child()).isEqualTo(new ChildResponse(CHILD_ID, "서준", 7, Gender.BOY, "지하철, 공룡 책",
			List.of(Fear.SOUND, Fear.WAITING)));
		assertThat(response.stories()).containsExactly(
			new HomeStoryResponse(13L, "서준이의 이야기 13", PlaceType.HAIR, Companion.DAD, LocalDate.of(2026, 12, 4),
				6, VisitStatus.NOT_VISITED, null),
			new HomeStoryResponse(12L, "서준이의 이야기 12", PlaceType.DENTIST, Companion.MOM,
				LocalDate.of(2026, 12, 3), 5, VisitStatus.NOT_VISITED, "/api/images/31"));
	}

	@Test
	void 쪽_수와_표지는_이야기_개수와_관계없이_한_번씩만_조회한다() {
		given(childService.findFirstChild(USER_ID)).willReturn(Optional.of(child()));
		given(storyRepository.findByChildIdOrderByCreatedAtDescIdDesc(CHILD_ID)).willReturn(List.of(
			story(3L, PlaceType.MART, Companion.MOM, "2026-12-04T03:00:00Z"),
			story(2L, PlaceType.HAIR, Companion.MOM, "2026-12-04T02:00:00Z"),
			story(1L, PlaceType.DENTIST, Companion.MOM, "2026-12-04T01:00:00Z")));

		homeService.getHome(USER_ID, null);

		verify(storyPageRepository, times(1)).countByStoryIds(anyCollection());
		verify(storyPageRepository, times(1)).findCoverImagesByStoryIds(anyCollection());
		verify(storyPageRepository, never()).findByStoryIdOrderByPageNoAsc(any());
	}

	@Test
	void 만든_날짜는_서울_시간대_기준이다() {
		given(childService.findFirstChild(USER_ID)).willReturn(Optional.of(child()));
		// UTC 2026-12-03 15:30 = 서울 2026-12-04 00:30
		given(storyRepository.findByChildIdOrderByCreatedAtDescIdDesc(CHILD_ID)).willReturn(List.of(
			story(12L, PlaceType.DENTIST, Companion.MOM, "2026-12-03T15:30:00Z")));

		HomeResponse response = homeService.getHome(USER_ID, null);

		assertThat(response.stories().get(0).createdAt()).isEqualTo(LocalDate.of(2026, 12, 4));
	}

	@Test
	void 아이는_있지만_이야기가_없으면_빈_목록이고_쪽을_조회하지_않는다() {
		given(childService.findFirstChild(USER_ID)).willReturn(Optional.of(child()));
		given(storyRepository.findByChildIdOrderByCreatedAtDescIdDesc(CHILD_ID)).willReturn(List.of());

		HomeResponse response = homeService.getHome(USER_ID, null);

		assertThat(response.child().id()).isEqualTo(CHILD_ID);
		assertThat(response.stories()).isEmpty();
		verify(storyPageRepository, never()).countByStoryIds(anyCollection());
		verify(storyPageRepository, never()).findCoverImagesByStoryIds(anyCollection());
	}

	@Test
	void childId를_지정하면_소유를_확인한_그_아이를_준다() {
		given(childService.getMyChild(USER_ID, CHILD_ID)).willReturn(child());
		given(storyRepository.findByChildIdOrderByCreatedAtDescIdDesc(CHILD_ID)).willReturn(List.of());

		HomeResponse response = homeService.getHome(USER_ID, CHILD_ID);

		assertThat(response.child().id()).isEqualTo(CHILD_ID);
		verify(childService, never()).findFirstChild(any());
	}

	@Test
	void 지정한_아이가_없으면_CHILD_NOT_FOUND() {
		given(childService.getMyChild(USER_ID, 999L)).willThrow(new BusinessException(ErrorCode.CHILD_NOT_FOUND));

		assertThatThrownBy(() -> homeService.getHome(USER_ID, 999L))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.CHILD_NOT_FOUND);
		verify(storyRepository, never()).findByChildIdOrderByCreatedAtDescIdDesc(any());
	}

	@Test
	void 다른_사용자의_아이면_FORBIDDEN이고_이야기를_읽지_않는다() {
		given(childService.getMyChild(OTHER_USER_ID, CHILD_ID)).willThrow(new BusinessException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> homeService.getHome(OTHER_USER_ID, CHILD_ID))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
		verify(storyRepository, never()).findByChildIdOrderByCreatedAtDescIdDesc(any());
	}
}
