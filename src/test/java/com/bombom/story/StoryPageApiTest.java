package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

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
 * PATCH·DELETE /api/stories/{storyId}/pages/{pageNo} (F-04, S5).
 * 이야기 생성 API(#8)가 아직 없으므로 테스트 데이터는 Repository 로 직접 저장한다.
 * "새로고침 후에도 유지"는 요청이 끝난 뒤 GET 으로 다시 조회하고 DB 값을 직접 읽어 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class StoryPageApiTest {

	private static final String PASSWORD = "story-page-test-pw";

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

	@Autowired
	StoryPageService storyPageService;

	@Autowired
	PlatformTransactionManager transactionManager;

	// ---------- PATCH 문장 고치기 ----------

	@Test
	void 문장을_고치면_200과_스펙_4장_형식을_주고_다시_조회해도_유지된다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 3);

		MvcResult result = mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 3)
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"서준이는 큰 의자에 앉아요. 의자가 천천히 눕듯이 기울어요.\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pageNo").value(3))
			.andExpect(jsonPath("$.text").value("서준이는 큰 의자에 앉아요. 의자가 천천히 눕듯이 기울어요."))
			.andExpect(jsonPath("$.edited").value(true))
			.andReturn();
		Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
		assertThat(body.keySet()).containsExactlyInAnyOrder("pageNo", "text", "edited");

		// 새로고침(다시 조회)
		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[2].pageNo").value(3))
			.andExpect(jsonPath("$.pages[2].text").value("서준이는 큰 의자에 앉아요. 의자가 천천히 눕듯이 기울어요."))
			.andExpect(jsonPath("$.pages[1].text").value("2쪽 문장"));
		assertThat(editedOf(storyId, 3)).isTrue();
		assertThat(editedOf(storyId, 2)).isFalse();
	}

	@Test
	void 문장을_고쳐도_장면_그림은_그대로() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		List<Long> pageIds = savePages(storyId, 2);
		Long imageId = saveSceneImage(owner.userId());
		markDone(pageIds.get(1), imageId);

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 2)
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"고친 문장\"}"))
			.andExpect(status().isOk());

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[1].text").value("고친 문장"))
			.andExpect(jsonPath("$.pages[1].imageStatus").value("DONE"))
			.andExpect(jsonPath("$.pages[1].imageUrl").value("/api/images/" + imageId));
		assertThat(imageRepository.existsById(imageId)).isTrue();
	}

	@Test
	void text_외의_필드가_오면_무시한다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		List<Long> pageIds = savePages(storyId, 2);
		Long imageId = saveSceneImage(owner.userId());
		markDone(pageIds.get(0), imageId);

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 1)
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"고친 문장\",\"pageNo\":2,\"sentenceType\":\"PRAISE\",\"guideLine\":\"바꾼 한마디\","
					+ "\"sceneType\":\"FINISH\",\"imageStatus\":\"PENDING\",\"imageUrl\":\"/api/images/1\","
					+ "\"imageId\":1,\"edited\":false}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pageNo").value(1))
			.andExpect(jsonPath("$.edited").value(true));

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages.length()").value(2))
			.andExpect(jsonPath("$.pages[0].pageNo").value(1))
			.andExpect(jsonPath("$.pages[0].text").value("고친 문장"))
			.andExpect(jsonPath("$.pages[0].sentenceType").value("DESCRIPTIVE"))
			.andExpect(jsonPath("$.pages[0].guideLine").value("1쪽 한마디"))
			.andExpect(jsonPath("$.pages[0].sceneType").value("CHAIR"))
			.andExpect(jsonPath("$.pages[0].imageStatus").value("DONE"))
			.andExpect(jsonPath("$.pages[0].imageUrl").value("/api/images/" + imageId));
		assertThat(editedOf(storyId, 1)).isTrue();
	}

	@Test
	void 빈_문장이면_400_VALIDATION_FAILED와_fieldErrors() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 2);

		for (String body : List.of("{\"text\":\"\"}", "{\"text\":\"   \"}", "{}", "{\"text\":null}")) {
			mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 1)
					.session(owner.session())
					.contentType(MediaType.APPLICATION_JSON)
					.content(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.fieldErrors[0].field").value("text"))
				.andExpect(jsonPath("$.fieldErrors[0].message").value("문장을 입력해 주세요."));
		}
		assertThat(editedOf(storyId, 1)).isFalse();
	}

	@Test
	void 전각_공백만_보내면_400_VALIDATION_FAILED이고_빈_문장이_저장되지_않는다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 2);

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 1)
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"　　\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("text"))
			.andExpect(jsonPath("$.fieldErrors[0].message").value("문장을 입력해 주세요."));

		assertThat(textOf(storyId, 1)).isEqualTo("1쪽 문장");
		assertThat(editedOf(storyId, 1)).isFalse();
	}

	@Test
	void 문장_앞뒤_공백은_지우고_저장한다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 1);

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 1)
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"　 고친 문장 　\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.text").value("고친 문장"));

		assertThat(textOf(storyId, 1)).isEqualTo("고친 문장");
	}

	@Test
	void 문장_고치기는_그사이_커밋된_그림_상태를_덮어쓰지_않는다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		List<Long> pageIds = savePages(storyId, 2);
		Long imageId = saveSceneImage(owner.userId());

		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			// 쪽을 PENDING 상태로 읽어 둔 뒤(영속성 컨텍스트에 옛 값이 남음)
			StoryPage loaded = storyPageRepository.findById(pageIds.get(0)).orElseThrow();
			assertThat(loaded.getImageStatus()).isEqualTo(ImageStatus.PENDING);
			// 비동기 그림 작업이 image_id·image_status 를 바꾼 상황
			markDone(pageIds.get(0), imageId);
			// 같은 쪽을 고친다 (서비스는 위에서 읽은 엔티티를 그대로 받음)
			storyPageService.editText(owner.userId(), storyId, 1, "고친 문장");
		});

		Map<String, Object> row = rowOf(pageIds.get(0));
		assertThat(row.get("text")).isEqualTo("고친 문장");
		assertThat(row.get("edited")).isEqualTo(true);
		assertThat(row.get("image_status")).isEqualTo("DONE");
		assertThat(((Number)row.get("image_id")).longValue()).isEqualTo(imageId);
	}

	@Test
	void 쪽_빼기의_번호_당기기는_그사이_커밋된_그림_상태를_덮어쓰지_않는다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		List<Long> pageIds = savePages(storyId, 3);
		Long imageId = saveSceneImage(owner.userId());

		new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
			// 3쪽을 PENDING 상태로 읽어 둔 뒤
			List<StoryPage> loaded = storyPageRepository.findByStoryIdOrderByPageNoAsc(storyId);
			assertThat(loaded.get(2).getImageStatus()).isEqualTo(ImageStatus.PENDING);
			// 비동기 그림 작업이 3쪽 그림을 완성한 상황
			markDone(pageIds.get(2), imageId);
			// 1쪽을 빼서 3쪽 번호가 2로 당겨진다
			storyPageService.deletePage(owner.userId(), storyId, 1);
		});

		Map<String, Object> row = rowOf(pageIds.get(2));
		assertThat(((Number)row.get("page_no")).intValue()).isEqualTo(2);
		assertThat(row.get("image_status")).isEqualTo("DONE");
		assertThat(((Number)row.get("image_id")).longValue()).isEqualTo(imageId);
	}

	@Test
	void 다른_사용자의_이야기_문장을_고치면_403_FORBIDDEN이고_바뀌지_않는다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 2);
		Owner other = newOwner();

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 1)
				.session(other.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"남이 고친 문장\"}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		assertThat(textOf(storyId, 1)).isEqualTo("1쪽 문장");
		assertThat(editedOf(storyId, 1)).isFalse();
	}

	@Test
	void 없는_이야기나_쪽의_문장을_고치면_404_STORY_NOT_FOUND() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 2);

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", 999_999, 1)
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"문장\"}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORY_NOT_FOUND"));

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 3)
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"문장\"}"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORY_NOT_FOUND"))
			.andExpect(jsonPath("$.message").value("이야기를 찾을 수 없어요."));
	}

	@Test
	void 로그인하지_않고_문장을_고치면_401_AUTH_REQUIRED() throws Exception {
		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", 1, 1)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"문장\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
	}

	// ---------- DELETE 쪽 빼기 ----------

	@Test
	void 가운데_쪽을_빼면_뒤_쪽_번호가_당겨지고_이야기_전체를_준다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		List<Long> pageIds = savePages(storyId, 5);
		Long imageId = saveSceneImage(owner.userId());
		markDone(pageIds.get(3), imageId); // 4쪽

		MvcResult result = mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 3)
				.session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(storyId))
			.andExpect(jsonPath("$.pages.length()").value(4))
			.andExpect(jsonPath("$.pages[*].pageNo").value(org.hamcrest.Matchers.contains(1, 2, 3, 4)))
			.andExpect(jsonPath("$.pages[*].text")
				.value(org.hamcrest.Matchers.contains("1쪽 문장", "2쪽 문장", "4쪽 문장", "5쪽 문장")))
			.andExpect(jsonPath("$.pages[2].imageUrl").value("/api/images/" + imageId))
			.andReturn();
		Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
		assertThat(body.keySet())
			.containsExactlyInAnyOrder("id", "title", "placeName", "companion", "visitStatus", "pages");

		// 새로고침(다시 조회)
		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[*].pageNo").value(org.hamcrest.Matchers.contains(1, 2, 3, 4)))
			.andExpect(jsonPath("$.pages[*].text")
				.value(org.hamcrest.Matchers.contains("1쪽 문장", "2쪽 문장", "4쪽 문장", "5쪽 문장")))
			.andExpect(jsonPath("$.pages[2].imageUrl").value("/api/images/" + imageId));
		assertThat(storyPageRepository.existsById(pageIds.get(2))).isFalse();
	}

	@Test
	void 첫_쪽을_빼면_모든_쪽_번호가_당겨진다() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 3);

		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 1).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[*].pageNo").value(org.hamcrest.Matchers.contains(1, 2)))
			.andExpect(jsonPath("$.pages[*].text").value(org.hamcrest.Matchers.contains("2쪽 문장", "3쪽 문장")));

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(jsonPath("$.pages[*].pageNo").value(org.hamcrest.Matchers.contains(1, 2)))
			.andExpect(jsonPath("$.pages[*].text").value(org.hamcrest.Matchers.contains("2쪽 문장", "3쪽 문장")));
	}

	@Test
	void 마지막_쪽을_빼면_앞_쪽은_그대로() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 3);

		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 3).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages[*].pageNo").value(org.hamcrest.Matchers.contains(1, 2)))
			.andExpect(jsonPath("$.pages[*].text").value(org.hamcrest.Matchers.contains("1쪽 문장", "2쪽 문장")));

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(jsonPath("$.pages[*].pageNo").value(org.hamcrest.Matchers.contains(1, 2)));
	}

	@Test
	void 차례로_빼서_한_쪽만_남으면_400_LAST_PAGE_CANNOT_DELETE() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 2);

		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 1).session(owner.session()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.pages.length()").value(1))
			.andExpect(jsonPath("$.pages[0].pageNo").value(1))
			.andExpect(jsonPath("$.pages[0].text").value("2쪽 문장"));

		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 1).session(owner.session()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("LAST_PAGE_CANNOT_DELETE"))
			.andExpect(jsonPath("$.message").value("마지막 한 쪽은 뺄 수 없어요."));

		mockMvc.perform(get("/api/stories/{storyId}", storyId).session(owner.session()))
			.andExpect(jsonPath("$.pages.length()").value(1))
			.andExpect(jsonPath("$.pages[0].text").value("2쪽 문장"));
	}

	@Test
	void 다른_사용자의_이야기_쪽을_빼면_403_FORBIDDEN이고_그대로() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 3);
		Owner other = newOwner();

		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 1).session(other.session()))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.pages").doesNotExist());

		assertThat(storyPageRepository.findByStoryIdOrderByPageNoAsc(storyId)).hasSize(3);
	}

	@Test
	void 없는_이야기나_쪽을_빼면_404_STORY_NOT_FOUND() throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 2);

		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", 999_999, 1).session(owner.session()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORY_NOT_FOUND"));

		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 5).session(owner.session()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORY_NOT_FOUND"));

		assertThat(storyPageRepository.findByStoryIdOrderByPageNoAsc(storyId)).hasSize(2);
	}

	@Test
	void 로그인하지_않고_쪽을_빼면_401_AUTH_REQUIRED() throws Exception {
		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", 1, 1))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
	}

	// ---------- 경로 값 형식 ----------

	@Test
	void 쪽_번호나_이야기_ID가_숫자가_아니면_400_VALIDATION_FAILED() throws Exception {
		Owner owner = newOwner();

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", 1, "abc")
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"문장\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", 1, "abc").session(owner.session()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", "abc", 1).session(owner.session()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	// ---------- 로그 ----------

	@Test
	void 로그에는_ID만_남고_문장은_남지_않는다(CapturedOutput output) throws Exception {
		Owner owner = newOwner();
		Long storyId = saveStory(owner.childId());
		savePages(storyId, 3);
		int before = output.getAll().length();

		mockMvc.perform(patch("/api/stories/{storyId}/pages/{pageNo}", storyId, 2)
				.session(owner.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"text\":\"로그에 남으면 안 되는 문장\"}"))
			.andExpect(status().isOk());
		mockMvc.perform(delete("/api/stories/{storyId}/pages/{pageNo}", storyId, 1).session(owner.session()))
			.andExpect(status().isOk());

		String log = output.getAll().substring(before);
		assertThat(log)
			.contains("문장 고치기: storyId=" + storyId + ", pageNo=2, userId=" + owner.userId())
			.contains("쪽 빼기: storyId=" + storyId + ", pageNo=1, userId=" + owner.userId())
			.doesNotContain("로그에 남으면 안 되는 문장")
			.doesNotContain("1쪽 문장")
			.doesNotContain("3쪽 문장")
			.doesNotContain("서준");
	}

	// ---------- 도우미 ----------

	private record Owner(Long userId, Long childId, MockHttpSession session) {
	}

	/** 아이가 1명 있는 새 계정을 만들고 로그인한 세션을 돌려준다 */
	private Owner newOwner() throws Exception {
		String email = "story-page-" + UUID.randomUUID() + "@example.com";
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

	private Long saveStory(Long childId) {
		return storyRepository.save(new Story(childId, "서준이의 치과 가는 날", PlaceType.DENTIST, "하늘치과",
			Companion.MOM, "충치가 생겨서 치료받으러 가요", null, List.of(), TextStatus.DONE)).getId();
	}

	/** 1쪽부터 count 쪽까지 저장하고 쪽 id 를 쪽 번호 순서로 돌려준다 */
	private List<Long> savePages(Long storyId, int count) {
		return java.util.stream.IntStream.rangeClosed(1, count)
			.mapToObj(pageNo -> storyPageRepository.save(new StoryPage(storyId, pageNo, pageNo + "쪽 문장",
				SentenceType.DESCRIPTIVE, pageNo + "쪽 한마디", SceneType.CHAIR, "scene " + pageNo)).getId())
			.toList();
	}

	private Long saveSceneImage(Long userId) {
		byte[] jpeg = {(byte)0xFF, (byte)0xD8, (byte)0xFF, 0x00};
		return imageRepository.save(new Image(userId, ImageKind.SCENE, "image/jpeg", jpeg)).getId();
	}

	private void markDone(Long pageId, Long imageId) {
		jdbcTemplate.update("UPDATE story_pages SET image_status = 'DONE', image_id = ? WHERE id = ?",
			imageId, pageId);
	}

	private boolean editedOf(Long storyId, int pageNo) {
		return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
			"SELECT edited FROM story_pages WHERE story_id = ? AND page_no = ?", Boolean.class, storyId, pageNo));
	}

	private Map<String, Object> rowOf(Long pageId) {
		return jdbcTemplate.queryForMap(
			"SELECT page_no, text, edited, image_id, image_status FROM story_pages WHERE id = ?", pageId);
	}

	private String textOf(Long storyId, int pageNo) {
		return jdbcTemplate.queryForObject(
			"SELECT text FROM story_pages WHERE story_id = ? AND page_no = ?", String.class, storyId, pageNo);
	}
}
