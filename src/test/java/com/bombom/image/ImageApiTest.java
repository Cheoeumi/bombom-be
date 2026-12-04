package com.bombom.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.bombom.auth.User;
import com.bombom.auth.UserRepository;
import com.jayway.jsonpath.JsonPath;

/**
 * POST /api/uploads, GET /api/images/{imageId} (F-03, F-04, F-06)
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ImageApiTest {

	private static final String ADMIN_EMAIL = "admin123@example.com";
	private static final String ADMIN_PASSWORD = "123";
	private static final String OTHER_EMAIL = "image-other@example.com";
	private static final String OTHER_PASSWORD = "other-pw";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@BeforeEach
	void createOtherUser() {
		if (!userRepository.existsByEmail(OTHER_EMAIL)) {
			userRepository.save(new User(OTHER_EMAIL, passwordEncoder.encode(OTHER_PASSWORD)));
		}
	}

	@Test
	void jpg를_올리면_201과_imageId를_돌려주고_DB에_바이트로_저장된다() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		byte[] data = ImageServiceTest.jpegBytes(2048);

		long imageId = upload(session, new MockMultipartFile("file", "place.jpg", "image/jpeg", data));

		// 서버 디스크가 아니라 images 테이블(bytea)에 저장됐는지 확인 → 재시작 후에도 같은 데이터
		Map<String, Object> row = jdbcTemplate.queryForMap(
			"SELECT user_id, kind, content_type, data FROM images WHERE id = ?", imageId);
		Long adminId = userRepository.findByEmail(ADMIN_EMAIL).orElseThrow().getId();
		assertThat(((Number)row.get("user_id")).longValue()).isEqualTo(adminId);
		assertThat(row.get("kind")).isEqualTo("UPLOAD");
		assertThat(row.get("content_type")).isEqualTo("image/jpeg");
		assertThat((byte[])row.get("data")).isEqualTo(data);
	}

	@Test
	void png도_올릴_수_있다() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(multipart("/api/uploads")
				.file(new MockMultipartFile("file", "place.png", "image/png", ImageServiceTest.pngBytes(100)))
				.session(session))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.imageId").isNumber());
	}

	@Test
	void jpg_png가_아니면_400_IMAGE_INVALID() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(multipart("/api/uploads")
				.file(new MockMultipartFile("file", "place.gif", "image/gif", "GIF89a....".getBytes()))
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("IMAGE_INVALID"))
			.andExpect(jsonPath("$.message").isNotEmpty());
	}

	@Test
	void Content_Type이_jpg여도_내용이_이미지가_아니면_400_IMAGE_INVALID() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(multipart("/api/uploads")
				.file(new MockMultipartFile("file", "fake.jpg", "image/jpeg", "<script>".getBytes()))
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("IMAGE_INVALID"));
	}

	@Test
	void 크기가_1MB를_넘으면_400_IMAGE_INVALID() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(multipart("/api/uploads")
				.file(new MockMultipartFile("file", "big.jpg", "image/jpeg", ImageServiceTest.jpegBytes(1_048_577)))
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("IMAGE_INVALID"));
	}

	@Test
	void 빈_파일은_400_IMAGE_INVALID() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(multipart("/api/uploads")
				.file(new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]))
				.session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("IMAGE_INVALID"));
	}

	@Test
	void 파일_없이_올리면_400_IMAGE_INVALID() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(multipart("/api/uploads").session(session))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("IMAGE_INVALID"));
	}

	@Test
	void 로그인하지_않고_업로드하면_401_AUTH_REQUIRED() throws Exception {
		mockMvc.perform(multipart("/api/uploads")
				.file(new MockMultipartFile("file", "place.jpg", "image/jpeg", ImageServiceTest.jpegBytes(100))))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
	}

	@Test
	void 내_이미지를_조회하면_Content_Type과_캐시_헤더와_바이트를_준다() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		byte[] data = ImageServiceTest.pngBytes(300);
		long imageId = upload(session, new MockMultipartFile("file", "place.png", "image/png", data));

		mockMvc.perform(get("/api/images/{imageId}", imageId).session(session))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "image/png"))
			.andExpect(header().string("Cache-Control", "private, max-age=86400"))
			.andExpect(content().bytes(data));
	}

	@Test
	void 없는_이미지는_404_IMAGE_NOT_FOUND() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);

		mockMvc.perform(get("/api/images/{imageId}", 999_999).session(session))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
	}

	@Test
	void 다른_사용자의_이미지는_403_FORBIDDEN() throws Exception {
		MockHttpSession owner = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		long imageId = upload(owner,
			new MockMultipartFile("file", "place.jpg", "image/jpeg", ImageServiceTest.jpegBytes(100)));

		MockHttpSession other = login(OTHER_EMAIL, OTHER_PASSWORD);
		mockMvc.perform(get("/api/images/{imageId}", imageId).session(other))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void 로그인하지_않고_조회하면_401_AUTH_REQUIRED() throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		long imageId = upload(session,
			new MockMultipartFile("file", "place.jpg", "image/jpeg", ImageServiceTest.jpegBytes(100)));

		mockMvc.perform(get("/api/images/{imageId}", imageId))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
	}

	@Test
	void 업로드_로그에는_ID만_남고_파일_이름은_남지_않는다(CapturedOutput output) throws Exception {
		MockHttpSession session = login(ADMIN_EMAIL, ADMIN_PASSWORD);
		String fileName = "secret-home-photo-7f3a.jpg";

		long imageId = upload(session,
			new MockMultipartFile("file", fileName, "image/jpeg", ImageServiceTest.jpegBytes(100)));

		assertThat(output.getAll()).contains("imageId=" + imageId).doesNotContain(fileName);
	}

	private long upload(MockHttpSession session, MockMultipartFile file) throws Exception {
		MvcResult result = mockMvc.perform(multipart("/api/uploads").file(file).session(session))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.imageId").isNumber())
			.andReturn();
		return ((Number)JsonPath.read(result.getResponse().getContentAsString(), "$.imageId")).longValue();
	}

	private MockHttpSession login(String email, String password) throws Exception {
		String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isOk())
			.andReturn();
		return (MockHttpSession)result.getRequest().getSession(false);
	}
}
