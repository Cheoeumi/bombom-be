package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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
 * GET /api/stories/{storyId} (F-04, S5).
 * 이야기 생성 API(#8)가 아직 없으므로 테스트 데이터는 Repository 로 직접 저장하고,
 * 그림 완성(PENDING → DONE)은 비동기 생성 흐름 대신 JdbcTemplate 으로 DB를 바꿔 흉내 낸다.
 * SQL 로그로 images 테이블을 읽지 않는지 확인하려고 show-sql 을 켠다.
 */
@SpringBootTest(properties = "spring.jpa.show-sql=true")
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class StoryApiTest {

	private static final String PASSWORD = "story-test-pw";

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

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Test
	void 내_이야기를_조회하면_200과_스펙_4장_형식을_준다() throws Exception {
		Owner owner = newOwner();
		Long imageId = saveSceneImage(owner.userId());
		Long storyId = saveStory(owner.childId(), "하늘치과");
		// 일부러 쪽 번호 역순으로 저장해 응답이 page_no 오름차순인지 확인한다
		savePage(storyId, 2, SentenceType.HELP, SceneType.WAIT);
		Long page1 = savePage(storyId, 1, SentenceType.DESCRIPTIVE, SceneType.ARRIVE);
		markDone(page1, imageId);

		MvcResult result = mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(storyId))
			.andExpect(jsonPath("$.title").value("서준이의 치과 가는 날"))
			.andExpect(jsonPath("$.placeName").value("하늘치과"))
			.andExpect(jsonPath("$.companion").value("MOM"))
			.andExpect(jsonPath("$.visitStatus").value("NOT_VISITED"))
			.andExpect(jsonPath("$.pages.length()").value(2))
			.andExpect(jsonPath("$.pages[0].pageNo").value(1))
			.andExpect(jsonPath("$.pages[0].text").value("1쪽 문장"))
			.andExpect(jsonPath("$.pages[0].sentenceType").value("DESCRIPTIVE"))
			.andExpect(jsonPath("$.pages[0].guideLine").value("1쪽 한마디"))
			.andExpect(jsonPath("$.pages[0].sceneType").value("ARRIVE"))
			.andExpect(jsonPath("$.pages[0].imageStatus").value("DONE"))
			.andExpect(jsonPath("$.pages[0].imageUrl").value("/api/images/" + imageId))
			.andExpect(jsonPath("$.pages[1].pageNo").value(2))
			.andExpect(jsonPath("$.pages[1].sentenceType").value("HELP"))
			.andExpect(jsonPath("$.pages[1].sceneType").value("WAIT"))
			.andExpect(jsonPath("$.pages[1].imageStatus").value("PENDING"))
			.andReturn();

		// 필드는 스펙 4장 그대로이고, imageUrl 은 null 이어도 키가 있다
		String json = result.getResponse().getContentAsString();
		Map<String, Object> body = JsonPath.read(json, "$");
		assertThat(body.keySet())
			.containsExactlyInAnyOrder("id", "title", "placeName", "companion", "visitStatus", "pages");
		Map<String, Object> pending = JsonPath.read(json, "$.pages[1]");
		assertThat(pending.keySet()).containsExactlyInAnyOrder("pageNo", "text", "sentenceType", "guideLine",
			"sceneType", "imageStatus", "imageUrl");
		assertThat(pending.get("imageUrl")).isNull();
	}

	@Test
	void 그림이_PENDING에서_DONE으로_바뀌면_다시_조회할_때_imageUrl이_채워진다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId(), "하늘치과");
		Long pageId = savePage(storyId, 1, SentenceType.DESCRIPTIVE, SceneType.ARRIVE);

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[0].imageStatus").value("PENDING"))
			.andExpect(jsonPath("$.pages[0].imageUrl").isEmpty());

		// 비동기 그림 생성이 끝나 쪽이 DONE 으로 바뀐 상황
		Long imageId = saveSceneImage(owner.userId());
		markDone(pageId, imageId);

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[0].imageStatus").value("DONE"))
			.andExpect(jsonPath("$.pages[0].imageUrl").value("/api/images/" + imageId));
	}

	@Test
	void 그림_생성이_FAILED인_쪽은_imageUrl이_null() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId(), "하늘치과");
		Long pageId = savePage(storyId, 1, SentenceType.DESCRIPTIVE, SceneType.ARRIVE);
		jdbcTemplate.update("UPDATE story_pages SET image_status = 'FAILED' WHERE id = ?", pageId);

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[0].imageStatus").value("FAILED"))
			.andExpect(jsonPath("$.pages[0].imageUrl").isEmpty());
	}

	@Test
	void 장소_이름이_없으면_placeName은_null() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId(), null);
		savePage(storyId, 1, SentenceType.DESCRIPTIVE, SceneType.ARRIVE);

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.placeName").isEmpty());
	}

	@Test
	void 조회할_때_이미지_바이트를_읽지_않는다(CapturedOutput output) throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId(), "하늘치과");
		Long pageId = savePage(storyId, 1, SentenceType.DESCRIPTIVE, SceneType.ARRIVE);
		markDone(pageId, saveSceneImage(owner.userId()));
		int before = output.getAll().length();

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk());

		String sql = output.getAll().substring(before).toLowerCase();
		assertThat(sql).contains("story_pages");
		assertThat(sql).doesNotContain("images");
	}

	@Test
	void 다른_사용자의_이야기를_조회하면_403_FORBIDDEN() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId(), "하늘치과");
		savePage(storyId, 1, SentenceType.DESCRIPTIVE, SceneType.ARRIVE);
		Owner other = newOwner();

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(other.session()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.title").doesNotExist())
			.andExpect(jsonPath("$.pages").doesNotExist());
	}

	@Test
	void 없는_이야기를_조회하면_404_STORY_NOT_FOUND() throws Exception {
		Owner owner = newOwner();

		mockMvc.perform(get("/api/stories/{storyId}", 999_999).session(owner.session()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORY_NOT_FOUND"))
			.andExpect(jsonPath("$.message").value("이야기를 찾을 수 없어요."));
	}

	@Test
	void 로그인하지_않으면_401_AUTH_REQUIRED() throws Exception {
		mockMvc.perform(get("/api/stories/{storyId}", 1))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
	}

	@Test
	void 로그에는_ID만_남고_아이_이름과_문장은_남지_않는다(CapturedOutput output) throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId(), "하늘치과");
		savePage(storyId, 1, SentenceType.DESCRIPTIVE, SceneType.ARRIVE);
		Owner other = newOwner();

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(other.session()))
			.andExpect(status().isForbidden());

		assertThat(output.getAll()).contains("storyId=" + storyId)
			.doesNotContain("서준이의 치과 가는 날")
			.doesNotContain("1쪽 문장");
	}

	private record Owner(Long userId, Long childId, MockHttpSession session) {
	}

	/** 아이가 1명 있는 새 계정을 만들고 로그인한 세션을 돌려준다 */
	private Owner newOwner() throws Exception {
		String email = "story-" + UUID.randomUUID() + "@example.com";
		User user = userRepository.save(new User(email, passwordEncoder.encode(PASSWORD)));
		Child child = childRepository.save(new Child(user.getId(), "서준", 7, Gender.BOY, "지하철",
			List.of(Fear.SOUND), CharacterDescriber.describe(Gender.BOY, 7)));
		String body = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isOk())
			.andReturn();
		return new Owner(user.getId(), child.getId(), (MockHttpSession)result.getRequest().getSession(false));
	}

	private Long saveStory(Long childId, String placeName) {
		return storyRepository.save(new Story(childId, "서준이의 치과 가는 날", PlaceType.DENTIST, placeName,
			Companion.MOM, "충치가 생겨서 치료받으러 가요", null, List.of(), TextStatus.DONE)).getId();
	}

	private Long savePage(Long storyId, int pageNo, SentenceType sentenceType, SceneType sceneType) {
		return storyPageRepository.save(new StoryPage(storyId, pageNo, pageNo + "쪽 문장", sentenceType,
			pageNo + "쪽 한마디", sceneType, "scene " + pageNo)).getId();
	}

	private Long saveSceneImage(Long userId) {
		byte[] jpeg = {(byte)0xFF, (byte)0xD8, (byte)0xFF, 0x00};
		return imageRepository.save(new Image(userId, ImageKind.SCENE, "image/jpeg", jpeg)).getId();
	}

	private void markDone(Long pageId, Long imageId) {
		jdbcTemplate.update("UPDATE story_pages SET image_status = 'DONE', image_id = ? WHERE id = ?",
			imageId, pageId);
	}
}
