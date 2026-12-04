package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.bombom.child.ChildService;
import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

/**
 * F-04 문장 고치기·쪽 빼기 — Service 단위 테스트
 */
@ExtendWith(MockitoExtension.class)
class StoryPageServiceTest {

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

	StoryPageService storyPageService;

	@BeforeEach
	void setUp() {
		storyPageService = new StoryPageService(storyRepository, storyPageRepository,
			new StoryOwnerChecker(childService));
	}

	private static Story story() {
		Story story = new Story(CHILD_ID, "서준이의 치과 가는 날", PlaceType.DENTIST, "하늘치과", Companion.MOM,
			"충치가 생겨서 치료받으러 가요", null, List.of(), TextStatus.DONE);
		ReflectionTestUtils.setField(story, "id", STORY_ID);
		return story;
	}

	private static StoryPage page(int pageNo) {
		StoryPage page = new StoryPage(STORY_ID, pageNo, pageNo + "쪽 문장", SentenceType.DESCRIPTIVE,
			pageNo + "쪽 한마디", SceneType.CHAIR, "scene " + pageNo);
		ReflectionTestUtils.setField(page, "id", 100L + pageNo);
		ReflectionTestUtils.setField(page, "imageStatus", ImageStatus.DONE);
		ReflectionTestUtils.setField(page, "imageId", 30L + pageNo);
		return page;
	}

	private static List<StoryPage> pages(int count) {
		List<StoryPage> pages = new ArrayList<>();
		for (int i = 1; i <= count; i++) {
			pages.add(page(i));
		}
		return pages;
	}

	// ---------- 문장 고치기 ----------

	@Test
	void 문장을_고치면_text만_바뀌고_edited가_true() {
		StoryPage page = page(3);
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdAndPageNo(STORY_ID, (short)3)).willReturn(Optional.of(page));

		StoryPageTextResponse response = storyPageService.editText(USER_ID, STORY_ID, 3, "고친 문장이에요.");

		verify(childService).getMyChild(USER_ID, CHILD_ID);
		assertThat(response).isEqualTo(new StoryPageTextResponse(3, "고친 문장이에요.", true));
		assertThat(page.getText()).isEqualTo("고친 문장이에요.");
		assertThat(page.isEdited()).isTrue();
	}

	@Test
	void 문장을_고쳐도_장면_그림과_다른_값은_그대로() {
		StoryPage page = page(3);
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdAndPageNo(STORY_ID, (short)3)).willReturn(Optional.of(page));

		storyPageService.editText(USER_ID, STORY_ID, 3, "고친 문장이에요.");

		assertThat(page.getImageId()).isEqualTo(33L);
		assertThat(page.getImageStatus()).isEqualTo(ImageStatus.DONE);
		assertThat(page.getSentenceType()).isEqualTo(SentenceType.DESCRIPTIVE);
		assertThat(page.getGuideLine()).isEqualTo("3쪽 한마디");
		assertThat(page.getSceneType()).isEqualTo(SceneType.CHAIR);
		assertThat(page.getSceneDesc()).isEqualTo("scene 3");
		assertThat(page.getPageNoValue()).isEqualTo(3);
	}

	@Test
	void 문장_고치기도_이야기_행을_잠근_뒤_실행한다() {
		StoryPage page = page(1);
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdAndPageNo(STORY_ID, (short)1)).willReturn(Optional.of(page));

		storyPageService.editText(USER_ID, STORY_ID, 1, "고친 문장");

		verify(storyRepository).findByIdForUpdate(STORY_ID);
		verify(storyRepository, never()).findById(any());
	}

	@Test
	void 요청의_문장은_앞뒤_공백을_strip으로_지운다() {
		assertThat(new StoryPageTextRequest("  고친 문장　").text()).isEqualTo("고친 문장");
		assertThat(new StoryPageTextRequest("　　").text()).isEmpty();
		assertThat(new StoryPageTextRequest(null).text()).isNull();
	}

	@Test
	void 문장_고치기_없는_이야기면_STORY_NOT_FOUND() {
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> storyPageService.editText(USER_ID, STORY_ID, 1, "문장"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.STORY_NOT_FOUND);
	}

	@Test
	void 문장_고치기_없는_쪽이면_STORY_NOT_FOUND() {
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdAndPageNo(STORY_ID, (short)9)).willReturn(Optional.empty());

		assertThatThrownBy(() -> storyPageService.editText(USER_ID, STORY_ID, 9, "문장"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.STORY_NOT_FOUND);
	}

	@Test
	void 문장_고치기_범위_밖_쪽_번호면_STORY_NOT_FOUND() {
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));

		assertThatThrownBy(() -> storyPageService.editText(USER_ID, STORY_ID, 0, "문장"))
			.extracting("errorCode").isEqualTo(ErrorCode.STORY_NOT_FOUND);
		assertThatThrownBy(() -> storyPageService.editText(USER_ID, STORY_ID, 40_000, "문장"))
			.extracting("errorCode").isEqualTo(ErrorCode.STORY_NOT_FOUND);
	}

	@Test
	void 문장_고치기_다른_사용자의_이야기면_FORBIDDEN이고_쪽을_바꾸지_않는다() {
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(childService.getMyChild(OTHER_USER_ID, CHILD_ID)).willThrow(new BusinessException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> storyPageService.editText(OTHER_USER_ID, STORY_ID, 1, "문장"))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
		verify(storyPageRepository, never()).findByStoryIdAndPageNo(any(), any());
	}

	// ---------- 쪽 빼기 ----------

	@Test
	void 가운데_쪽을_빼면_뒤_쪽_번호가_당겨진다() {
		List<StoryPage> pages = pages(5);
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdOrderByPageNoAsc(STORY_ID)).willReturn(pages);

		StoryResponse response = storyPageService.deletePage(USER_ID, STORY_ID, 3);

		verify(storyPageRepository).delete(pages.get(2));
		assertThat(response.pages()).extracting(StoryPageResponse::pageNo).containsExactly(1, 2, 3, 4);
		assertThat(response.pages()).extracting(StoryPageResponse::text)
			.containsExactly("1쪽 문장", "2쪽 문장", "4쪽 문장", "5쪽 문장");
		// 그림은 쪽을 따라 그대로 간다
		assertThat(response.pages()).extracting(StoryPageResponse::imageUrl)
			.containsExactly("/api/images/31", "/api/images/32", "/api/images/34", "/api/images/35");
	}

	@Test
	void 쪽을_지운_뒤_번호가_작은_쪽부터_하나씩_바꾼다() {
		List<StoryPage> pages = pages(3);
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdOrderByPageNoAsc(STORY_ID)).willReturn(pages);

		storyPageService.deletePage(USER_ID, STORY_ID, 1);

		// delete → flush → (2→1) flush → (3→2) flush
		InOrder order = inOrder(storyPageRepository);
		order.verify(storyPageRepository).delete(pages.get(0));
		order.verify(storyPageRepository, org.mockito.Mockito.times(3)).flush();
		assertThat(pages.get(1).getPageNoValue()).isEqualTo(1);
		assertThat(pages.get(2).getPageNoValue()).isEqualTo(2);
	}

	@Test
	void 마지막_쪽을_빼면_앞_쪽_번호는_그대로() {
		List<StoryPage> pages = pages(3);
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdOrderByPageNoAsc(STORY_ID)).willReturn(pages);

		StoryResponse response = storyPageService.deletePage(USER_ID, STORY_ID, 3);

		assertThat(response.pages()).extracting(StoryPageResponse::text).containsExactly("1쪽 문장", "2쪽 문장");
		assertThat(response.pages()).extracting(StoryPageResponse::pageNo).containsExactly(1, 2);
	}

	@Test
	void 한_쪽뿐이면_LAST_PAGE_CANNOT_DELETE이고_지우지_않는다() {
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdOrderByPageNoAsc(STORY_ID)).willReturn(pages(1));

		assertThatThrownBy(() -> storyPageService.deletePage(USER_ID, STORY_ID, 1))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.LAST_PAGE_CANNOT_DELETE);
		verify(storyPageRepository, never()).delete(any());
	}

	@Test
	void 쪽_빼기_없는_이야기면_STORY_NOT_FOUND() {
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.empty());

		assertThatThrownBy(() -> storyPageService.deletePage(USER_ID, STORY_ID, 1))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.STORY_NOT_FOUND);
	}

	@Test
	void 쪽_빼기_없는_쪽이면_STORY_NOT_FOUND이고_지우지_않는다() {
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(storyPageRepository.findByStoryIdOrderByPageNoAsc(STORY_ID)).willReturn(pages(3));

		assertThatThrownBy(() -> storyPageService.deletePage(USER_ID, STORY_ID, 4))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.STORY_NOT_FOUND);
		verify(storyPageRepository, never()).delete(any());
	}

	@Test
	void 쪽_빼기_다른_사용자의_이야기면_FORBIDDEN이고_쪽을_읽지_않는다() {
		given(storyRepository.findByIdForUpdate(STORY_ID)).willReturn(Optional.of(story()));
		given(childService.getMyChild(OTHER_USER_ID, CHILD_ID)).willThrow(new BusinessException(ErrorCode.FORBIDDEN));

		assertThatThrownBy(() -> storyPageService.deletePage(OTHER_USER_ID, STORY_ID, 1))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
		verify(storyPageRepository, never()).findByStoryIdOrderByPageNoAsc(any());
		verify(storyPageRepository, never()).delete(any());
	}
}
