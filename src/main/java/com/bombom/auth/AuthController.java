package com.bombom.auth;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * F-01 로그인. 로그아웃(POST /api/auth/logout)은 SecurityConfig 에서 세션을 만료시킨다.
 */
@RestController
@RequiredArgsConstructor
public class AuthController {

	private final AuthService authService;
	private final SecurityContextRepository securityContextRepository;

	@PostMapping("/api/auth/login")
	public LoginResponse login(@Valid @RequestBody LoginRequest request,
		HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
		Authentication authentication = authService.authenticate(request);

		// 세션 고정 공격 방지: 기존 세션이 있으면 세션 ID를 새로 발급
		if (httpRequest.getSession(false) != null) {
			httpRequest.changeSessionId();
		}

		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		SecurityContextHolder.setContext(context);
		securityContextRepository.saveContext(context, httpRequest, httpResponse);

		return LoginResponse.from((LoginUser) authentication.getPrincipal());
	}
}
