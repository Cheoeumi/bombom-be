package com.bombom.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * F-01 로그인·로그아웃 (회원가입 제외)
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthApiTest {

	private static final String ADMIN_LOGIN = """
		{"email":"admin123@example.com","password":"123"}
		""";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Test
	void 관리자_계정이_만들어지고_비밀번호는_해시로_저장된다() {
		User admin = userRepository.findByEmail("admin123@example.com").orElseThrow();
		assertThat(admin.getPasswordHash()).isNotEqualTo("123").startsWith("$2");
	}

	@Test
	void 로그인_성공하면_세션이_생기고_인증된_요청이_가능하다() throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON).content(ADMIN_LOGIN))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value("admin123@example.com"))
			.andReturn();

		MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
		assertThat(session).isNotNull();

		// 인증을 통과해 홈이 200 (관리자 계정은 아이가 없을 수 있어 child 값은 보지 않는다, #14)
		mockMvc.perform(get("/api/home").session(session))
			.andExpect(status().isOk());
	}

	@Test
	void 비밀번호가_틀리면_401_INVALID_CREDENTIALS() throws Exception {
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"admin123@example.com\",\"password\":\"wrong\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	void 빈_값으로_로그인하면_400_VALIDATION_FAILED() throws Exception {
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"\",\"password\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.fieldErrors.length()").value(2));
	}

	@Test
	void 로그인하지_않고_home을_호출하면_401_AUTH_REQUIRED() throws Exception {
		mockMvc.perform(get("/api/home"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_REQUIRED"));
	}

	@Test
	void 로그아웃하면_같은_세션으로_다시_요청해도_401() throws Exception {
		MvcResult login = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON).content(ADMIN_LOGIN))
			.andExpect(status().isOk())
			.andReturn();
		MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

		mockMvc.perform(post("/api/auth/logout").session(session))
			.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/home").session(session))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void GET으로는_로그아웃되지_않는다() throws Exception {
		MockHttpSession session = login();

		mockMvc.perform(get("/api/auth/logout").session(session))
			.andExpect(status().isNotFound());

		// 세션이 그대로라 인증을 통과한다 (홈 200, #14)
		mockMvc.perform(get("/api/home").session(session))
			.andExpect(status().isOk());
	}

	@Test
	void JSON이_아닌_요청은_400_VALIDATION_FAILED_본문을_준다() throws Exception {
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.TEXT_PLAIN).content(ADMIN_LOGIN))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.message").isNotEmpty());
	}

	@Test
	void 세션에_비밀번호_해시가_남지_않는다() throws Exception {
		MockHttpSession session = login();

		SecurityContext context = (SecurityContext) session.getAttribute(
			HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
		LoginUser loginUser = (LoginUser) context.getAuthentication().getPrincipal();
		assertThat(loginUser.getPasswordHash()).isNull();
		assertThat(context.getAuthentication().getCredentials()).isNull();
	}

	private MockHttpSession login() throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON).content(ADMIN_LOGIN))
			.andExpect(status().isOk())
			.andReturn();
		return (MockHttpSession) result.getRequest().getSession(false);
	}
}
