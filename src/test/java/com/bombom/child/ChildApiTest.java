package com.bombom.child;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.jayway.jsonpath.JsonPath;

/**
 * POST /api/children, PUT /api/children/{childId} (F-02)
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ChildApiTest {

	private static final String PASSWORD = "child-test-pw";
	private static final String SEOJUN = """
		{"name":"서준","age":7,"gender":"BOY","likes":"지하철, 공룡 책","fears":["SOUND","WAITING"]}
		""";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Test
	void 아이를_등록하면_201과_스펙_4장_응답을_준다() throws Exception {
		MockHttpSession session = newUserSession();

		MvcResult result = mockMvc.perform(post("/api/children").session(session)
				.contentType(MediaType.APPLICATION_JSON).content(SEOJUN))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.name").value("서준"))
			.andExpect(jsonPath("$.age").value(7))
			.andExpect(jsonPath("$.gender").value("BOY"))
			.andExpect(jsonPath("$.likes").value("지하철, 공룡 책"))
			.andExpect(jsonPath("$.fears[0]").value("SOUND"))
			.andExpect(jsonPath("$.fears[1]").value("WAITING"))
			.andReturn();

		// 응답 필드는 스펙 4장의 6개뿐이다 (character_desc 는 응답에 넣지 않음)
		Map<String, Object> body = JsonPath.read(result.getResponse().getContentAsString(), "$");
		assertThat(body.keySet()).containsExactlyInAnyOrder("id", "name", "age", "gender", "likes", "fears");

		long childId = ((Number)body.get("id")).longValue();
		Map<String, Object> row = jdbcTemplate.queryForMap(
			"SELECT character_desc FROM children WHERE id = ?", childId);
		assertThat(row.get("character_desc"))
			.isEqualTo("a 7-year-old Korean boy, short brown hair, yellow t-shirt, navy pants");
	}

	@Test
	void 이미_아이가_1명_있는_계정으로_다시_등록하면_409_CHILD_ALREADY_EXISTS() throws Exception {
		MockHttpSession session = newUserSession();
		createChild(session, SEOJUN);

		mockMvc.perform(post("/api/children").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":"하윤","age":5,"gender":"GIRL","fears":["CROWD"]}
					"""))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CHILD_ALREADY_EXISTS"))
			.andExpect(jsonPath("$.message").value("이미 등록된 아이가 있어요."));

		Long userId = currentUserId(session);
		Integer count = jdbcTemplate.queryForObject(
			"SELECT COUNT(*) FROM children WHERE user_id = ?", Integer.class, userId);
		assertThat(count).isEqualTo(1);
	}

	@Test
	void 수정한_내용이_DB에_저장되어_다시_읽어도_유지된다() throws Exception {
		MockHttpSession session = newUserSession();
		long childId = createChild(session, SEOJUN);

		mockMvc.perform(put("/api/children/{childId}", childId).session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":"하윤","age":9,"gender":"GIRL","likes":"그림 그리기","fears":["CROWD","LIGHT"]}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(childId))
			.andExpect(jsonPath("$.name").value("하윤"))
			.andExpect(jsonPath("$.age").value(9))
			.andExpect(jsonPath("$.gender").value("GIRL"))
			.andExpect(jsonPath("$.likes").value("그림 그리기"))
			.andExpect(jsonPath("$.fears[0]").value("CROWD"))
			.andExpect(jsonPath("$.fears[1]").value("LIGHT"))
			.andExpect(jsonPath("$.characterDesc").doesNotExist());

		// 새로고침 = 서버가 DB에서 다시 읽는 것. 영속성 컨텍스트를 거치지 않고 테이블을 직접 읽는다
		Map<String, Object> row = jdbcTemplate.queryForMap(
			"SELECT name, age, gender, likes, CAST(fears AS VARCHAR) AS fears, character_desc,"
				+ " created_at, updated_at FROM children WHERE id = ?", childId);
		assertThat(row.get("name")).isEqualTo("하윤");
		assertThat(((Number)row.get("age")).intValue()).isEqualTo(9);
		assertThat(row.get("gender")).isEqualTo("GIRL");
		assertThat(row.get("likes")).isEqualTo("그림 그리기");
		// 문자열로 한 번 더 감싸지 않고 JSON 배열로 저장된다
		assertThat(row.get("fears").toString().replace(" ", "")).isEqualTo("[\"CROWD\",\"LIGHT\"]");
		assertThat(row.get("character_desc")).isEqualTo(CharacterDescriber.describe(Gender.GIRL, 9));
		assertThat(row.get("updated_at")).isNotNull();
	}

	@Test
	void 없는_아이를_수정하면_404_CHILD_NOT_FOUND() throws Exception {
		MockHttpSession session = newUserSession();

		mockMvc.perform(put("/api/children/{childId}", 999_999).session(session)
				.contentType(MediaType.APPLICATION_JSON).content(SEOJUN))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("CHILD_NOT_FOUND"));
	}

	@Test
	void 다른_사용자의_아이를_수정하면_403_FORBIDDEN이고_DB는_그대로다() throws Exception {
		MockHttpSession owner = newUserSession();
		long childId = createChild(owner, SEOJUN);
		MockHttpSession other = newUserSession();

		mockMvc.perform(put("/api/children/{childId}", childId).session(other)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":"남의아이","age":3,"gender":"GIRL","fears":["TOUCH"]}
					"""))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		String name = jdbcTemplate.queryForObject("SELECT name FROM children WHERE id = ?", String.class, childId);
		assertThat(name).isEqualTo("서준");
	}

	@Test
	void 로그인하지_않으면_401_AUTH_REQUIRED() throws Exception {
		mockMvc.perform(post("/api/children").contentType(MediaType.APPLICATION_JSON).content(SEOJUN))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
		mockMvc.perform(put("/api/children/{childId}", 1).contentType(MediaType.APPLICATION_JSON).content(SEOJUN))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
	}

	@Test
	void 필수값이_비어_있으면_400_VALIDATION_FAILED와_fieldErrors를_준다() throws Exception {
		MockHttpSession session = newUserSession();

		mockMvc.perform(post("/api/children").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":" ","fears":[]}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists())
			.andExpect(jsonPath("$.fieldErrors[?(@.field == 'age')]").exists())
			.andExpect(jsonPath("$.fieldErrors[?(@.field == 'gender')]").exists())
			.andExpect(jsonPath("$.fieldErrors[?(@.field == 'fears')]").exists());
	}

	@Test
	void 이름이_10자를_넘으면_400() throws Exception {
		assertValidationFailed("""
			{"name":"가나다라마바사아자차카","age":7,"gender":"BOY","fears":["SOUND"]}
			""", "name");
	}

	@Test
	void 이름이_공백뿐이면_400과_name_fieldError() throws Exception {
		assertValidationFailed("""
			{"name":"   ","age":7,"gender":"BOY","fears":["SOUND"]}
			""", "name");
	}

	@Test
	void 앞뒤_공백을_지운_뒤에도_이름이_10자를_넘으면_400() throws Exception {
		assertValidationFailed("""
			{"name":"  가나다라마바사아자차카  ","age":7,"gender":"BOY","fears":["SOUND"]}
			""", "name");
	}

	@Test
	void 앞뒤_공백을_지우면_10자_이내인_이름과_50자_이내인_좋아하는_것은_통과하고_공백_없이_저장된다() throws Exception {
		MockHttpSession session = newUserSession();
		long childId = createChild(session, "{\"name\":\"  가나다라마바사아자차  \",\"age\":7,\"gender\":\"BOY\","
			+ "\"likes\":\"  " + "가".repeat(50) + "  \",\"fears\":[\"SOUND\"]}");

		Map<String, Object> row = jdbcTemplate.queryForMap("SELECT name, likes FROM children WHERE id = ?", childId);
		assertThat(row.get("name")).isEqualTo("가나다라마바사아자차");
		assertThat(row.get("likes")).isEqualTo("가".repeat(50));
	}

	@Test
	void 수정할_때_이름과_좋아하는_것의_앞뒤_공백을_지우고_공백뿐인_좋아하는_것은_null로_저장한다() throws Exception {
		MockHttpSession session = newUserSession();
		long childId = createChild(session, SEOJUN);

		mockMvc.perform(put("/api/children/{childId}", childId).session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":"  하윤 ","age":9,"gender":"GIRL","likes":"   ","fears":["CROWD"]}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("하윤"))
			.andExpect(jsonPath("$.likes").doesNotExist());

		Map<String, Object> row = jdbcTemplate.queryForMap("SELECT name, likes FROM children WHERE id = ?", childId);
		assertThat(row.get("name")).isEqualTo("하윤");
		assertThat(row.get("likes")).isNull();
	}

	@Test
	void 나이가_1_미만이면_400() throws Exception {
		assertValidationFailed("""
			{"name":"서준","age":0,"gender":"BOY","fears":["SOUND"]}
			""", "age");
	}

	@Test
	void 나이가_18_초과면_400() throws Exception {
		assertValidationFailed("""
			{"name":"서준","age":19,"gender":"BOY","fears":["SOUND"]}
			""", "age");
	}

	@Test
	void 좋아하는_것이_50자를_넘으면_400() throws Exception {
		assertValidationFailed("{\"name\":\"서준\",\"age\":7,\"gender\":\"BOY\",\"likes\":\"" + "가".repeat(51)
			+ "\",\"fears\":[\"SOUND\"]}", "likes");
	}

	@Test
	void 경계값_이름_10자_나이_1과_18_좋아하는_것_50자는_통과한다() throws Exception {
		createChild(newUserSession(), "{\"name\":\"가나다라마바사아자차\",\"age\":1,\"gender\":\"GIRL\",\"likes\":\""
			+ "가".repeat(50) + "\",\"fears\":[\"UNKNOWN\"]}");
		createChild(newUserSession(), """
			{"name":"서준","age":18,"gender":"BOY","fears":["SOUND","WAITING","TOUCH","LIGHT","SMELL","CROWD","CHANGE","UNKNOWN"]}
			""");
	}

	@Test
	void 스펙에_없는_성별_코드는_400() throws Exception {
		MockHttpSession session = newUserSession();

		mockMvc.perform(post("/api/children").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":"서준","age":7,"gender":"OTHER","fears":["SOUND"]}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void 스펙에_없는_fears_코드는_400() throws Exception {
		MockHttpSession session = newUserSession();

		mockMvc.perform(post("/api/children").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":"서준","age":7,"gender":"BOY","fears":["DARK"]}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void 수정_요청도_같은_검증을_한다() throws Exception {
		MockHttpSession session = newUserSession();
		long childId = createChild(session, SEOJUN);

		mockMvc.perform(put("/api/children/{childId}", childId).session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":"서준","age":7,"gender":"BOY","fears":[]}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("fears"));
	}

	@Test
	void 아이_사진_실명_진단명_필드가_테이블에_없다() {
		List<String> columns = jdbcTemplate.queryForList(
			"SELECT LOWER(column_name) FROM information_schema.columns WHERE LOWER(table_name) = 'children'",
			String.class);

		assertThat(columns).containsExactlyInAnyOrder("id", "user_id", "name", "age", "gender", "likes", "fears",
			"character_desc", "created_at", "updated_at");
	}

	@Test
	void 사진_실명_진단명을_보내도_저장되거나_응답되지_않는다() throws Exception {
		MockHttpSession session = newUserSession();

		mockMvc.perform(post("/api/children").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"name":"서준","age":7,"gender":"BOY","fears":["SOUND"],
					 "realName":"김서준","photo":"data:image/jpeg;base64,AAAA","diagnosis":"진단명"}
					"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.realName").doesNotExist())
			.andExpect(jsonPath("$.photo").doesNotExist())
			.andExpect(jsonPath("$.diagnosis").doesNotExist());
	}

	@Test
	void 로그에는_ID만_남고_아이_이름은_남지_않는다(CapturedOutput output) throws Exception {
		MockHttpSession session = newUserSession();
		String name = "로그금지이름";

		long childId = createChild(session,
			"{\"name\":\"" + name + "\",\"age\":7,\"gender\":\"BOY\",\"likes\":\"비밀좋아함\",\"fears\":[\"SOUND\"]}");
		mockMvc.perform(put("/api/children/{childId}", childId).session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"" + name + "\",\"age\":8,\"gender\":\"BOY\",\"fears\":[\"SOUND\"]}"))
			.andExpect(status().isOk());

		assertThat(output.getAll()).contains("childId=" + childId)
			.doesNotContain(name)
			.doesNotContain("비밀좋아함");
	}

	private void assertValidationFailed(String body, String field) throws Exception {
		mockMvc.perform(post("/api/children").session(newUserSession())
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors[0].field").value(field));
	}

	private long createChild(MockHttpSession session, String body) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/children").session(session)
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isCreated())
			.andReturn();
		return ((Number)JsonPath.read(result.getResponse().getContentAsString(), "$.id")).longValue();
	}

	private Long currentUserId(MockHttpSession session) {
		return userRepository.findByEmail((String)session.getAttribute("testEmail")).orElseThrow().getId();
	}

	/** 아이가 없는 새 계정을 만들고 로그인한 세션을 돌려준다 */
	private MockHttpSession newUserSession() throws Exception {
		String email = "child-" + UUID.randomUUID() + "@example.com";
		userRepository.save(new User(email, passwordEncoder.encode(PASSWORD)));
		String body = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isOk())
			.andReturn();
		MockHttpSession session = (MockHttpSession)result.getRequest().getSession(false);
		session.setAttribute("testEmail", email);
		return session;
	}
}
