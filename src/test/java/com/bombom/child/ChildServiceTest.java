package com.bombom.child;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.bombom.auth.User;
import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

/**
 * F-02 아이 프로필 등록·수정 — Service 단위 테스트
 */
@ExtendWith(MockitoExtension.class)
class ChildServiceTest {

	private static final Long USER_ID = 1L;
	private static final Long OTHER_USER_ID = 2L;

	@Mock
	ChildRepository childRepository;

	@InjectMocks
	ChildService childService;

	private static ChildRequest request(String name, int age, Gender gender, String likes, List<Fear> fears) {
		return new ChildRequest(name, age, gender, likes, fears);
	}

	private static Child child(Long id, Long userId) {
		Child child = new Child(userId, "서준", 7, Gender.BOY, "지하철", List.of(Fear.SOUND),
			CharacterDescriber.describe(Gender.BOY, 7));
		ReflectionTestUtils.setField(child, "id", id);
		return child;
	}

	private void givenUserExists() {
		given(childRepository.lockUser(USER_ID)).willReturn(Optional.of(new User("a@example.com", "hash")));
	}

	private void givenSaveAssignsId(long id) {
		given(childRepository.save(any(Child.class))).willAnswer(invocation -> {
			Child child = invocation.getArgument(0);
			ReflectionTestUtils.setField(child, "id", id);
			return child;
		});
	}

	@Test
	void 아이를_등록하면_입력값과_character_desc를_저장하고_응답에는_6개_필드만_준다() {
		givenUserExists();
		given(childRepository.existsByUserId(USER_ID)).willReturn(false);
		givenSaveAssignsId(10L);

		ChildResponse response = childService.create(USER_ID,
			request("서준", 7, Gender.BOY, "지하철, 공룡 책", List.of(Fear.SOUND, Fear.WAITING)));

		assertThat(response).isEqualTo(new ChildResponse(10L, "서준", 7, Gender.BOY, "지하철, 공룡 책",
			List.of(Fear.SOUND, Fear.WAITING)));
		ArgumentCaptor<Child> captor = ArgumentCaptor.forClass(Child.class);
		verify(childRepository).save(captor.capture());
		Child saved = captor.getValue();
		assertThat(saved.getUserId()).isEqualTo(USER_ID);
		assertThat(saved.getCharacterDesc())
			.isEqualTo("a 7-year-old Korean boy, short brown hair, yellow t-shirt, navy pants");
	}

	@Test
	void 이미_아이가_있는_계정이면_CHILD_ALREADY_EXISTS() {
		givenUserExists();
		given(childRepository.existsByUserId(USER_ID)).willReturn(true);

		assertThatThrownBy(() -> childService.create(USER_ID,
			request("서준", 7, Gender.BOY, null, List.of(Fear.SOUND))))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.CHILD_ALREADY_EXISTS);
		verify(childRepository, never()).save(any());
	}

	@Test
	void 등록_전에_사용자_행을_잠가_동시_등록을_막는다() {
		givenUserExists();
		given(childRepository.existsByUserId(USER_ID)).willReturn(false);
		givenSaveAssignsId(10L);

		childService.create(USER_ID, request("서준", 7, Gender.BOY, null, List.of(Fear.SOUND)));

		verify(childRepository).lockUser(USER_ID);
	}

	@Test
	void 좋아하는_것이_비어_있으면_null로_저장한다() {
		givenUserExists();
		given(childRepository.existsByUserId(USER_ID)).willReturn(false);
		givenSaveAssignsId(10L);

		ChildResponse response = childService.create(USER_ID,
			request("서준", 7, Gender.BOY, "  ", List.of(Fear.SOUND)));

		assertThat(response.likes()).isNull();
	}

	@Test
	void 이름과_좋아하는_것의_앞뒤_공백을_지우고_저장한다() {
		givenUserExists();
		given(childRepository.existsByUserId(USER_ID)).willReturn(false);
		givenSaveAssignsId(10L);

		ChildResponse response = childService.create(USER_ID,
			request("  서준 ", 7, Gender.BOY, "\t지하철, 공룡 책  ", List.of(Fear.SOUND)));

		assertThat(response.name()).isEqualTo("서준");
		assertThat(response.likes()).isEqualTo("지하철, 공룡 책");
	}

	@Test
	void 수정할_때도_이름과_좋아하는_것의_앞뒤_공백을_지운다() {
		Child child = child(5L, USER_ID);
		given(childRepository.findById(5L)).willReturn(Optional.of(child));

		childService.update(USER_ID, 5L, request(" 하윤  ", 9, Gender.GIRL, "   ", List.of(Fear.CROWD)));

		assertThat(child.getName()).isEqualTo("하윤");
		assertThat(child.getLikes()).isNull();
	}

	@Test
	void 요청_DTO는_만들_때_이름과_좋아하는_것의_앞뒤_공백을_지운다() {
		ChildRequest request = new ChildRequest("  서준  ", 7, Gender.BOY, " 지하철 ", List.of(Fear.SOUND));

		assertThat(request.name()).isEqualTo("서준");
		assertThat(request.likes()).isEqualTo("지하철");
		assertThat(new ChildRequest(null, 7, Gender.BOY, null, List.of(Fear.SOUND)).name()).isNull();
	}

	@Test
	void 같은_fears_코드를_여러_번_보내면_한_번만_저장한다() {
		givenUserExists();
		given(childRepository.existsByUserId(USER_ID)).willReturn(false);
		givenSaveAssignsId(10L);

		ChildResponse response = childService.create(USER_ID,
			request("서준", 7, Gender.BOY, null, List.of(Fear.WAITING, Fear.SOUND, Fear.WAITING)));

		assertThat(response.fears()).containsExactly(Fear.WAITING, Fear.SOUND);
	}

	@Test
	void 수정하면_모든_값을_바꾸고_성별_나이에_맞게_character_desc를_다시_만든다() {
		Child child = child(5L, USER_ID);
		given(childRepository.findById(5L)).willReturn(Optional.of(child));

		ChildResponse response = childService.update(USER_ID, 5L,
			request("하윤", 9, Gender.GIRL, "그림 그리기", List.of(Fear.CROWD)));

		assertThat(response).isEqualTo(
			new ChildResponse(5L, "하윤", 9, Gender.GIRL, "그림 그리기", List.of(Fear.CROWD)));
		assertThat(child.getCharacterDesc()).isEqualTo(CharacterDescriber.describe(Gender.GIRL, 9))
			.startsWith("a 9-year-old Korean girl, ");
	}

	@Test
	void 없는_아이를_수정하면_CHILD_NOT_FOUND() {
		given(childRepository.findById(99L)).willReturn(Optional.empty());

		assertThatThrownBy(() -> childService.update(USER_ID, 99L,
			request("서준", 7, Gender.BOY, null, List.of(Fear.SOUND))))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.CHILD_NOT_FOUND);
	}

	@Test
	void 다른_사용자의_아이를_수정하면_FORBIDDEN이고_값이_바뀌지_않는다() {
		Child child = child(5L, OTHER_USER_ID);
		given(childRepository.findById(5L)).willReturn(Optional.of(child));

		assertThatThrownBy(() -> childService.update(USER_ID, 5L,
			request("하윤", 9, Gender.GIRL, null, List.of(Fear.CROWD))))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);
		assertThat(child.getName()).isEqualTo("서준");
	}

	@Test
	void 내_아이_조회는_소유자면_아이를_돌려준다() {
		Child child = child(5L, USER_ID);
		given(childRepository.findById(5L)).willReturn(Optional.of(child));

		assertThat(childService.getMyChild(USER_ID, 5L)).isSameAs(child);
	}

	@Test
	void 첫_번째_아이가_없으면_빈_값이다() {
		given(childRepository.findFirstByUserIdOrderByIdAsc(USER_ID)).willReturn(Optional.empty());

		assertThat(childService.findFirstChild(USER_ID)).isEmpty();
	}

	@Test
	void character_desc는_성별과_나이로_만들고_스펙_예시와_같은_형식이다() {
		assertThat(CharacterDescriber.describe(Gender.BOY, 7))
			.isEqualTo("a 7-year-old Korean boy, short brown hair, yellow t-shirt, navy pants");
		assertThat(CharacterDescriber.describe(Gender.GIRL, 5))
			.isEqualTo("a 5-year-old Korean girl, shoulder-length brown hair, pink t-shirt, navy pants");
	}
}
