package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.bombom.ai.AiCallException;
import com.bombom.ai.ImageAiClient;
import com.bombom.ai.SceneTestImages;
import com.bombom.ai.StoryAiFixtures;
import com.bombom.ai.TextAiClient;
import com.bombom.auth.User;
import com.bombom.auth.UserRepository;
import com.bombom.child.CharacterDescriber;
import com.bombom.child.Child;
import com.bombom.child.ChildRepository;
import com.bombom.child.Fear;
import com.bombom.child.Gender;
import com.bombom.image.Image;
import com.bombom.image.ImageKind;
import com.bombom.image.ImageRepository;
import com.jayway.jsonpath.JsonPath;

/**
 * POST /api/stories (F-03, S4). 문장 생성 AI는 가짜 응답(mock)으로 바꾼다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class StoryCreateApiTest {

	private static final String PASSWORD = "create-test-pw";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	ChildRepository childRepository;

	@Autowired
	ImageRepository imageRepository;

	@Autowired
	StoryRepository storyRepository;

	@Autowired
	StoryPageRepository storyPageRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@MockitoBean
	TextAiClient textAiClient;

	@MockitoBean
	ImageAiClient imageAiClient;

	@Test
	void 저장이_끝나면_장면_그림을_비동기로_채운다() throws Exception {
		Owner owner = newOwner();
		when(textAiClient.chat(anyList())).thenReturn(StoryAiFixtures.VALID_DENTIST_JSON);
		when(imageAiClient.generate(anyString(), anyList())).thenReturn(SceneTestImages.png(64, 64));

		MvcResult result = mockMvc.perform(post("/api/stories").session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(owner.childId(), "[]")))
			.andExpect(status().isCreated())
			.andReturn();
		Long storyId = ((Number)JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();

		await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
			assertThat(storyPageRepository.findByStoryIdOrderByPageNoAsc(storyId))
				.extracting(StoryPage::getImageStatus).containsOnly(ImageStatus.DONE));
		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[0].imageUrl").isNotEmpty());
	}

	@Test
	void 문장_생성까지_끝나면_201과_PENDING_그림으로_응답하고_저장한다() throws Exception {
		Owner owner = newOwner();
		Long uploadId = saveImage(owner.userId(), ImageKind.UPLOAD);
		when(textAiClient.chat(anyList())).thenReturn(StoryAiFixtures.VALID_DENTIST_JSON);

		MvcResult result = mockMvc.perform(post("/api/stories").session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(owner.childId(), "[" + uploadId + "]")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.title").value("서준이의 치과 가는 날"))
			.andExpect(jsonPath("$.textStatus").value("DONE"))
			.andExpect(jsonPath("$.pages.length()").value(5))
			.andExpect(jsonPath("$.pages[0].pageNo").value(1))
			.andExpect(jsonPath("$.pages[0].sentenceType").value("DESCRIPTIVE"))
			.andExpect(jsonPath("$.pages[0].guideLine").value("내가 먼저 다녀왔어."))
			.andExpect(jsonPath("$.pages[3].sceneType").value("TOOL_SOUND"))
			.andExpect(jsonPath("$.pages[4].imageStatus").value("PENDING"))
			.andExpect(jsonPath("$.pages[4].imageUrl").isEmpty())
			.andReturn();

		Long storyId = ((Number)JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
		Story story = storyRepository.findById(storyId).orElseThrow();
		assertThat(story.getChildId()).isEqualTo(owner.childId());
		assertThat(story.getPlaceName()).isEqualTo("하늘치과");
		assertThat(story.getUploadImageIds()).containsExactly(uploadId);
		assertThat(story.getVisitStatus()).isEqualTo(VisitStatus.NOT_VISITED);
		assertThat(storyPageRepository.findByStoryIdOrderByPageNoAsc(storyId))
			.extracting(StoryPage::getPageNoValue).containsExactly(1, 2, 3, 4, 5);
	}

	@Test
	void 문장_생성이_실패하면_502_AI_TEXT_FAILED이고_이야기를_저장하지_않는다() throws Exception {
		Owner owner = newOwner();
		when(textAiClient.chat(anyList())).thenThrow(new AiCallException("timeout"));
		long before = storyRepository.count();

		mockMvc.perform(post("/api/stories").session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(owner.childId(), "[]")))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.code").value("AI_TEXT_FAILED"));

		assertThat(storyRepository.count()).isEqualTo(before);
	}

	@Test
	void 필수_입력이_비면_400_VALIDATION_FAILED() throws Exception {
		Owner owner = newOwner();

		mockMvc.perform(post("/api/stories").session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"childId\":" + owner.childId() + ",\"reason\":\"  \"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.length()").value(3));
	}

	@Test
	void 같은_사진을_두_번_보내면_한_번만_저장한다() throws Exception {
		Owner owner = newOwner();
		Long uploadId = saveImage(owner.userId(), ImageKind.UPLOAD);
		when(textAiClient.chat(anyList())).thenReturn(StoryAiFixtures.VALID_DENTIST_JSON);

		MvcResult result = mockMvc.perform(post("/api/stories").session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(owner.childId(), "[" + uploadId + "," + uploadId + "]")))
			.andExpect(status().isCreated())
			.andReturn();

		Long storyId = ((Number)JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
		assertThat(storyRepository.findById(storyId).orElseThrow().getUploadImageIds()).containsExactly(uploadId);
	}

	@Test
	void 사진이_4장이면_400() throws Exception {
		Owner owner = newOwner();

		mockMvc.perform(post("/api/stories").session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(owner.childId(), "[1,2,3,4]")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void 다른_사용자의_아이로_만들면_403() throws Exception {
		Owner me = newOwner();
		Owner other = newOwner();

		mockMvc.perform(post("/api/stories").session(me.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(other.childId(), "[]")))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void 다른_사용자의_사진을_쓰면_403_없는_사진이나_장면_그림이면_404() throws Exception {
		Owner me = newOwner();
		Owner other = newOwner();
		Long othersUpload = saveImage(other.userId(), ImageKind.UPLOAD);
		Long mySceneImage = saveImage(me.userId(), ImageKind.SCENE);

		mockMvc.perform(post("/api/stories").session(me.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(me.childId(), "[" + othersUpload + "]")))
			.andExpect(status().isForbidden());

		mockMvc.perform(post("/api/stories").session(me.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(me.childId(), "[" + mySceneImage + "]")))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));

		mockMvc.perform(post("/api/stories").session(me.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(me.childId(), "[999999999]")))
			.andExpect(status().isNotFound());
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(post("/api/stories")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body(1L, "[]")))
			.andExpect(status().isUnauthorized());
	}

	private static String body(Long childId, String uploadImageIds) {
		return """
			{"childId":%d,"placeType":"DENTIST","companion":"MOM","placeName":" 하늘치과 ",
			 "reason":"충치 치료","uploadImageIds":%s,"placeNotes":"대기실에 TV가 있어요"}
			""".formatted(childId, uploadImageIds);
	}

	private record Owner(Long userId, Long childId, MockHttpSession session) {
	}

	private Owner newOwner() throws Exception {
		String email = "create-" + UUID.randomUUID() + "@example.com";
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

	private Long saveImage(Long userId, ImageKind kind) {
		return imageRepository.save(new Image(userId, kind, "image/jpeg", new byte[] {(byte)0xFF, (byte)0xD8, (byte)0xFF}))
			.getId();
	}
}
