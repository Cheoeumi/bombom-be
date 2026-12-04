package com.bombom.story;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bombom.auth.LoginUser;

import lombok.RequiredArgsConstructor;

/**
 * 홈 (아이의 책장) (F-06, S2). 앱 시작 시 로그인 확인에도 쓴다 (CLAUDE.md 6장).
 */
@RestController
@RequiredArgsConstructor
public class HomeController {

	private final HomeService homeService;

	@GetMapping("/api/home")
	public HomeResponse getHome(@AuthenticationPrincipal LoginUser loginUser,
		@RequestParam(required = false) Long childId) {
		return homeService.getHome(loginUser.getId(), childId);
	}
}
