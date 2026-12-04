package com.bombom.visit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.bombom.ai.ImageAiClient;
import com.bombom.ai.StoryAiFixtures;
import com.bombom.ai.TextAiClient;
import com.bombom.ai.TextAiClient.ChatMessage;
import com.bombom.auth.User;
import com.bombom.auth.UserRepository;
import com.bombom.child.CharacterDescriber;
import com.bombom.child.Child;
import com.bombom.child.ChildRepository;
import com.bombom.child.Fear;
import com.bombom.child.Gender;
import com.bombom.story.Companion;
import com.bombom.story.PlaceType;
import com.bombom.story.Story;
import com.bombom.story.StoryRepository;
import com.bombom.story.TextStatus;
import com.bombom.story.VisitStatus;

/**
 * POST /api/stories/{storyId}/visits (F-05, S6)와 다음 이야기 반영.
 */
@SpringBootTest
@AutoConfigureMockMvc
class VisitApiTest {

	private static final String PASSWORD = "visit-test-pw";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	ChildRepository childRepository;

	@Autowired
	StoryRepository storyRepository;

	@Autowired
	VisitRepository visitRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@MockitoBean
	TextAiClient textAiClient;

	@MockitoBean
	ImageAiClient imageAiClient;

	@Test
	void 기록을_남기면_201이고_이야기가_다녀왔어요로_바뀐다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId(), PlaceType.DENTIST);

		MvcResult result = mockMvc.perform(post("/api/stories/{storyId}/visits", storyId).session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"visitedOn":"2026-12-05","feeling":"A_LITTLE_HARD",
					 "wentWell":" 대기실에서 지하철 책을 보며 잘 기다렸어요. ","hardPoints":"   "}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.storyVisitStatus").value("VISITED"))
			.andReturn();

		assertThat(storyRepository.findById(storyId).orElseThrow().getVisitStatus()).isEqualTo(VisitStatus.VISITED);
		Long visitId = ((Number)com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id"))
			.longValue();
		Visit visit = visitRepository.findById(visitId).orElseThrow();
		assertThat(visit.getVisitedOn()).isEqualTo(LocalDate.of(2026, 12, 5));
		assertThat(visit.getFeeling()).isEqualTo(Feeling.A_LITTLE_HARD);
		assertThat(visit.getWentWell()).isEqualTo("대기실에서 지하철 책을 보며 잘 기다렸어요.");
		assertThat(visit.getHardPoints()).isNull();

		// S2 홈 카드 상태
		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.stories[0].visitStatus").value("VISITED"));
	}

	@Test
	void 오늘_어땠나요가_없거나_200자를_넘거나_코드가_틀리면_400() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId(), PlaceType.DENTIST);

		mockMvc.perform(post("/api/stories/{storyId}/visits", storyId).session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"visitedOn\":\"2026-12-05\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("feeling"));

		mockMvc.perform(post("/api/stories/{storyId}/visits", storyId).session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"visitedOn\":\"2026-12-05\",\"feeling\":\"CALM\",\"hardPoints\":\"" + "가".repeat(201)
					+ "\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("hardPoints"));

		mockMvc.perform(post("/api/stories/{storyId}/visits", storyId).session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"visitedOn\":\"2026-12-05\",\"feeling\":\"GOOD\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

		assertThat(storyRepository.findById(storyId).orElseThrow().getVisitStatus())
			.isEqualTo(VisitStatus.NOT_VISITED);
	}

	@Test
	void 다른_사용자의_이야기면_403_없는_이야기면_404() throws Exception {
		Owner me = newOwner();
		Owner other = newOwner();
		Long othersStory = saveStory(other.childId(), PlaceType.DENTIST);
		String body = "{\"visitedOn\":\"2026-12-05\",\"feeling\":\"CALM\"}";

		mockMvc.perform(post("/api/stories/{storyId}/visits", othersStory).session(me.session())
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		mockMvc.perform(post("/api/stories/{storyId}/visits", 999_999_999L).session(me.session())
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORY_NOT_FOUND"));

		assertThat(storyRepository.findById(othersStory).orElseThrow().getVisitStatus())
			.isEqualTo(VisitStatus.NOT_VISITED);
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(post("/api/stories/{storyId}/visits", 1L)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"visitedOn\":\"2026-12-05\",\"feeling\":\"CALM\"}"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void 같은_장소의_최근_기록_3개가_다음_이야기_프롬프트에_들어간다() throws Exception {
		Owner owner = newOwner();
		Long dentist1 = saveStory(owner.childId(), PlaceType.DENTIST);
		Long dentist2 = saveStory(owner.childId(), PlaceType.DENTIST);
		Long mart = saveStory(owner.childId(), PlaceType.MART);
		visitRepository.save(new Visit(dentist1, LocalDate.of(2026, 11, 1), Feeling.CALM, null, "가장 오래된 기록"));
		visitRepository.save(new Visit(dentist1, LocalDate.of(2026, 11, 10), Feeling.CALM, null, "두 번째 기록"));
		visitRepository.save(new Visit(dentist2, LocalDate.of(2026, 11, 20), Feeling.A_LITTLE_HARD, "잘 기다렸어요",
			"세 번째 기록"));
		visitRepository.save(new Visit(dentist2, LocalDate.of(2026, 12, 1), Feeling.VERY_HARD, null,
			"드릴 소리에 울먹였어요"));
		visitRepository.save(new Visit(mart, LocalDate.of(2026, 12, 2), Feeling.VERY_HARD, null, "마트 기록"));
		when(textAiClient.chat(anyList())).thenReturn(StoryAiFixtures.VALID_DENTIST_JSON);

		mockMvc.perform(post("/api/stories").session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"childId":%d,"placeType":"DENTIST","companion":"MOM","reason":"충치 치료","uploadImageIds":[]}
					""".formatted(owner.childId())))
			.andExpect(status().isCreated());

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<ChatMessage>> captor = ArgumentCaptor.forClass(List.class);
		verify(textAiClient).chat(captor.capture());
		String user = captor.getValue().get(1).content();
		assertThat(user)
			.contains("드릴 소리에 울먹였어요", "많이 힘들었어요", "세 번째 기록", "잘 기다렸어요", "두 번째 기록")
			.doesNotContain("가장 오래된 기록", "마트 기록");
		assertThat(user.indexOf("드릴 소리에 울먹였어요")).isLessThan(user.indexOf("세 번째 기록"));
	}

	private record Owner(Long userId, Long childId, MockHttpSession session) {
	}

	private Owner newOwner() throws Exception {
		String email = "visit-" + UUID.randomUUID() + "@example.com";
		User user = userRepository.save(new User(email, passwordEncoder.encode(PASSWORD)));
		Child child = childRepository.save(new Child(user.getId(), "서준", 7, Gender.BOY, "지하철 책",
			List.of(Fear.SOUND), CharacterDescriber.describe(Gender.BOY, 7)));
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
			.andExpect(status().isOk())
			.andReturn();
		return new Owner(user.getId(), child.getId(), (MockHttpSession)result.getRequest().getSession(false));
	}

	private Long saveStory(Long childId, PlaceType placeType) {
		return storyRepository.save(new Story(childId, "서준이의 이야기", placeType, null, Companion.MOM, "이유", null,
			List.of(), TextStatus.DONE)).getId();
	}
}
