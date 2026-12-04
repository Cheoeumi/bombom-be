package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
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
 * GET /api/home (F-06, S2).
 * 이야기 생성 API(#8)가 아직 없으므로 테스트 데이터는 Repository 로 직접 저장하고,
 * 만든 시각·그림 완성은 JdbcTemplate 으로 DB 를 바꿔 흉내 낸다.
 * SQL 로그로 images 테이블을 읽지 않는지 확인하려고 show-sql 을 켠다.
 */
@SpringBootTest(properties = "spring.jpa.show-sql=true")
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class HomeApiTest {

	private static final String PASSWORD = "home-test-pw";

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
	void 가입_직후_아이가_없으면_200과_child_null_빈_목록() throws Exception {
		Account account = newAccount();

		MvcResult result = mockMvc.perform(get("/api/home").session(account.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.child").isEmpty())
			.andExpect(jsonPath("$.stories").isArray())
			.andExpect(jsonPath("$.stories.length()").value(0))
			.andReturn();

		// 스펙 4장 그대로 { "child": null, "stories": [] } (child 키가 null 로 있음)
		Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
		assertThat(body.keySet()).containsExactlyInAnyOrder("child", "stories");
		assertThat(body.get("child")).isNull();
	}

	@Test
	void 내_아이와_이야기를_최신순으로_스펙_4장_형식으로_준다() throws Exception {
		Account owner = newAccountWithChild();
		Long imageId = saveSceneImage(owner.userId());
		Long older = saveStory(owner.childId(), "서준이의 치과 가는 날", PlaceType.DENTIST, Companion.MOM,
			"2026-12-03T01:00:00Z");
		Long page1 = savePage(older, 1);
		savePage(older, 2);
		savePage(older, 3);
		markDone(page1, imageId);
		Long newer = saveStory(owner.childId(), "서준이의 미용실 가는 날", PlaceType.HAIR, Companion.DAD,
			"2026-12-04T01:00:00Z");
		savePage(newer, 1);
		savePage(newer, 2);
		jdbcTemplate.update("UPDATE stories SET visit_status = 'VISITED' WHERE id = ?", newer);

		MvcResult result = mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.child.id").value(owner.childId()))
			.andExpect(jsonPath("$.child.name").value("서준"))
			.andExpect(jsonPath("$.child.age").value(7))
			.andExpect(jsonPath("$.child.gender").value("BOY"))
			.andExpect(jsonPath("$.child.likes").value("지하철, 공룡 책"))
			.andExpect(jsonPath("$.child.fears[0]").value("SOUND"))
			.andExpect(jsonPath("$.child.fears[1]").value("WAITING"))
			.andExpect(jsonPath("$.stories.length()").value(2))
			.andExpect(jsonPath("$.stories[0].id").value(newer))
			.andExpect(jsonPath("$.stories[0].title").value("서준이의 미용실 가는 날"))
			.andExpect(jsonPath("$.stories[0].placeType").value("HAIR"))
			.andExpect(jsonPath("$.stories[0].companion").value("DAD"))
			.andExpect(jsonPath("$.stories[0].createdAt").value("2026-12-04"))
			.andExpect(jsonPath("$.stories[0].pageCount").value(2))
			.andExpect(jsonPath("$.stories[0].visitStatus").value("VISITED"))
			.andExpect(jsonPath("$.stories[0].coverImageUrl").isEmpty())
			.andExpect(jsonPath("$.stories[1].id").value(older))
			.andExpect(jsonPath("$.stories[1].title").value("서준이의 치과 가는 날"))
			.andExpect(jsonPath("$.stories[1].placeType").value("DENTIST"))
			.andExpect(jsonPath("$.stories[1].companion").value("MOM"))
			.andExpect(jsonPath("$.stories[1].createdAt").value("2026-12-03"))
			.andExpect(jsonPath("$.stories[1].pageCount").value(3))
			.andExpect(jsonPath("$.stories[1].visitStatus").value("NOT_VISITED"))
			.andExpect(jsonPath("$.stories[1].coverImageUrl").value("/api/images/" + imageId))
			.andReturn();

		// 필드는 스펙 4장 그대로다 (character_desc, placeName 등 추가 필드 없음)
		String json = result.getResponse().getContentAsString();
		Map<String, Object> body = JsonPath.read(json, "$");
		assertThat(body.keySet()).containsExactlyInAnyOrder("child", "stories");
		Map<String, Object> child = JsonPath.read(json, "$.child");
		assertThat(child.keySet()).containsExactlyInAnyOrder("id", "name", "age", "gender", "likes", "fears");
		Map<String, Object> story = JsonPath.read(json, "$.stories[0]");
		assertThat(story.keySet()).containsExactlyInAnyOrder("id", "title", "placeType", "companion", "createdAt",
			"pageCount", "visitStatus", "coverImageUrl");
	}

	@Test
	void 만든_시각이_같으면_id가_큰_이야기가_먼저() throws Exception {
		Account owner = newAccountWithChild();
		Long first = saveStory(owner.childId(), "서준이의 치과 가는 날", PlaceType.DENTIST, Companion.MOM,
			"2026-12-03T01:00:00Z");
		Long second = saveStory(owner.childId(), "서준이의 마트 가는 날", PlaceType.MART, Companion.MOM,
			"2026-12-03T01:00:00Z");

		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.stories[0].id").value(second))
			.andExpect(jsonPath("$.stories[1].id").value(first));
	}

	@Test
	void 이야기가_없으면_child와_빈_목록() throws Exception {
		Account owner = newAccountWithChild();

		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.child.id").value(owner.childId()))
			.andExpect(jsonPath("$.stories.length()").value(0));
	}

	@Test
	void 표지는_1쪽_그림이_PENDING이나_FAILED면_null이고_DONE이면_주소() throws Exception {
		Account owner = newAccountWithChild();
		Long pending = saveStory(owner.childId(), "서준이의 치과 가는 날", PlaceType.DENTIST, Companion.MOM,
			"2026-12-04T03:00:00Z");
		savePage(pending, 1);
		Long failed = saveStory(owner.childId(), "서준이의 미용실 가는 날", PlaceType.HAIR, Companion.MOM,
			"2026-12-04T02:00:00Z");
		Long failedPage = savePage(failed, 1);
		jdbcTemplate.update("UPDATE story_pages SET image_status = 'FAILED' WHERE id = ?", failedPage);
		// 2쪽 그림만 DONE 이어도 표지는 1쪽 기준이므로 null
		Long onlyPage2Done = saveStory(owner.childId(), "서준이의 마트 가는 날", PlaceType.MART, Companion.MOM,
			"2026-12-04T01:00:00Z");
		savePage(onlyPage2Done, 1);
		markDone(savePage(onlyPage2Done, 2), saveSceneImage(owner.userId()));

		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.stories.length()").value(3))
			.andExpect(jsonPath("$.stories[0].id").value(pending))
			.andExpect(jsonPath("$.stories[0].coverImageUrl").isEmpty())
			.andExpect(jsonPath("$.stories[1].id").value(failed))
			.andExpect(jsonPath("$.stories[1].coverImageUrl").isEmpty())
			.andExpect(jsonPath("$.stories[2].id").value(onlyPage2Done))
			.andExpect(jsonPath("$.stories[2].coverImageUrl").isEmpty());

		// 비동기 그림 생성이 끝나 1쪽이 DONE 이 되면 표지 주소가 채워진다
		Long imageId = saveSceneImage(owner.userId());
		markDone(storyPageRepository.findByStoryIdAndPageNo(pending, (short)1).orElseThrow().getId(), imageId);

		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.stories[0].coverImageUrl").value("/api/images/" + imageId));
	}

	@Test
	void 일쪽을_빼면_당겨진_새_1쪽_그림이_표지가_되고_쪽_수가_줄어든다() throws Exception {
		Account owner = newAccountWithChild();
		Long storyId = saveStory(owner.childId(), "서준이의 치과 가는 날", PlaceType.DENTIST, Companion.MOM,
			"2026-12-03T01:00:00Z");
		Long oldCover = saveSceneImage(owner.userId());
		Long newCover = saveSceneImage(owner.userId());
		markDone(savePage(storyId, 1), oldCover);
		markDone(savePage(storyId, 2), newCover);
		savePage(storyId, 3);

		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.stories[0].pageCount").value(3))
			.andExpect(jsonPath("$.stories[0].coverImageUrl").value("/api/images/" + oldCover));

		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 1).session(owner.session()))
			.andExpect(status().isOk());

		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.stories[0].pageCount").value(2))
			.andExpect(jsonPath("$.stories[0].coverImageUrl").value("/api/images/" + newCover));
	}

	@Test
	void 다른_계정으로_로그인하면_내_아이와_이야기가_보이지_않는다() throws Exception {
		Account owner = newAccountWithChild();
		Long myStory = saveStory(owner.childId(), "서준이의 치과 가는 날", PlaceType.DENTIST, Companion.MOM,
			"2026-12-03T01:00:00Z");
		savePage(myStory, 1);

		// 아이가 없는 다른 계정: 내 아이가 아니라 null
		Account empty = newAccount();
		mockMvc.perform(get("/api/home").session(empty.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.child").isEmpty())
			.andExpect(jsonPath("$.stories.length()").value(0));

		// 아이가 있는 다른 계정: 자기 아이만 보이고 내 이야기는 없다
		Account other = newAccountWithChild();
		mockMvc.perform(get("/api/home").session(other.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.child.id").value(other.childId()))
			.andExpect(jsonPath("$.stories.length()").value(0));

		// 내 childId 를 직접 지정해도 403 이고 내용은 내려가지 않는다
		mockMvc.perform(get("/api/home").param("childId", owner.childId().toString()).session(other.session()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.child").doesNotExist())
			.andExpect(jsonPath("$.stories").doesNotExist());
	}

	@Test
	void childId를_지정하면_그_아이의_책장을_준다() throws Exception {
		Account owner = newAccountWithChild();
		Long storyId = saveStory(owner.childId(), "서준이의 치과 가는 날", PlaceType.DENTIST, Companion.MOM,
			"2026-12-03T01:00:00Z");

		mockMvc.perform(get("/api/home").param("childId", owner.childId().toString()).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.child.id").value(owner.childId()))
			.andExpect(jsonPath("$.stories[0].id").value(storyId));
	}

	@Test
	void 없는_childId면_404_CHILD_NOT_FOUND() throws Exception {
		Account owner = newAccountWithChild();

		mockMvc.perform(get("/api/home").param("childId", "999999").session(owner.session()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("CHILD_NOT_FOUND"));
	}

	@Test
	void 가입_직후라도_없는_childId를_지정하면_404_CHILD_NOT_FOUND() throws Exception {
		Account account = newAccount();

		mockMvc.perform(get("/api/home").param("childId", "999999").session(account.session()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("CHILD_NOT_FOUND"));
	}

	@Test
	void childId_형식이_잘못되면_400_VALIDATION_FAILED() throws Exception {
		Account owner = newAccountWithChild();

		mockMvc.perform(get("/api/home").param("childId", "abc").session(owner.session()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void 로그인하지_않으면_401_AUTH_REQUIRED() throws Exception {
		mockMvc.perform(get("/api/home"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
	}

	@Test
	void 조회할_때_이미지_바이트를_읽지_않는다(CapturedOutput output) throws Exception {
		Account owner = newAccountWithChild();
		Long storyId = saveStory(owner.childId(), "서준이의 치과 가는 날", PlaceType.DENTIST, Companion.MOM,
			"2026-12-03T01:00:00Z");
		markDone(savePage(storyId, 1), saveSceneImage(owner.userId()));
		int before = output.getAll().length();

		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.stories[0].coverImageUrl").isNotEmpty());

		String sql = output.getAll().substring(before).toLowerCase();
		assertThat(sql).contains("story_pages");
		assertThat(sql).doesNotContain("images");
	}

	@Test
	void 로그에는_ID만_남고_아이_이름과_제목은_남지_않는다(CapturedOutput output) throws Exception {
		Account owner = newAccountWithChild();
		Long storyId = saveStory(owner.childId(), "서준이의 치과 가는 날", PlaceType.DENTIST, Companion.MOM,
			"2026-12-03T01:00:00Z");
		savePage(storyId, 1);
		Account other = newAccountWithChild();
		int before = output.getAll().length();

		mockMvc.perform(get("/api/home").session(owner.session()))
			.andExpect(status().isOk());
		mockMvc.perform(get("/api/home").param("childId", owner.childId().toString()).session(other.session()))
			.andExpect(status().isForbidden());

		String logs = output.getAll().substring(before);
		assertThat(logs).contains("childId=" + owner.childId())
			.doesNotContain("서준")
			.doesNotContain("치과 가는 날");
	}

	private record Account(Long userId, Long childId, MockHttpSession session) {
	}

	/** 아이가 없는 새 계정(가입 직후)을 만들고 로그인한 세션을 돌려준다 */
	private Account newAccount() throws Exception {
		String email = "home-" + UUID.randomUUID() + "@example.com";
		User user = userRepository.save(new User(email, passwordEncoder.encode(PASSWORD)));
		return new Account(user.getId(), null, login(email));
	}

	/** 아이가 1명 있는 새 계정을 만들고 로그인한 세션을 돌려준다 */
	private Account newAccountWithChild() throws Exception {
		String email = "home-" + UUID.randomUUID() + "@example.com";
		User user = userRepository.save(new User(email, passwordEncoder.encode(PASSWORD)));
		Child child = childRepository.save(new Child(user.getId(), "서준", 7, Gender.BOY, "지하철, 공룡 책",
			List.of(Fear.SOUND, Fear.WAITING), CharacterDescriber.describe(Gender.BOY, 7)));
		return new Account(user.getId(), child.getId(), login(email));
	}

	private MockHttpSession login(String email) throws Exception {
		String body = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isOk())
			.andReturn();
		return (MockHttpSession)result.getRequest().getSession(false);
	}

	private Long saveStory(Long childId, String title, PlaceType placeType, Companion companion, String createdAt) {
		Long id = storyRepository.save(new Story(childId, title, placeType, "하늘치과", companion,
			"충치가 생겨서 치료받으러 가요", null, List.of(), TextStatus.DONE)).getId();
		jdbcTemplate.update("UPDATE stories SET created_at = ? WHERE id = ?",
			Timestamp.from(Instant.parse(createdAt)), id);
		return id;
	}

	private Long savePage(Long storyId, int pageNo) {
		return storyPageRepository.save(new StoryPage(storyId, pageNo, pageNo + "쪽 문장", SentenceType.DESCRIPTIVE,
			pageNo + "쪽 한마디", SceneType.ARRIVE, "scene " + pageNo)).getId();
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
