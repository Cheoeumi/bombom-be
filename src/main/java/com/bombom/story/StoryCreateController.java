package com.bombom.story;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bombom.auth.LoginUser;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 이야기 만들기 (F-03, S4). 문장 생성까지 끝나면 201, 그림은 비동기로 채워진다.
 */
@RestController
@RequiredArgsConstructor
public class StoryCreateController {

	private final StoryCreateService storyCreateService;

	@PostMapping("/api/stories")
	@ResponseStatus(HttpStatus.CREATED)
	public StoryCreateResponse create(@AuthenticationPrincipal LoginUser loginUser,
		@Valid @RequestBody StoryCreateRequest request) {
		return storyCreateService.create(loginUser.getId(), request);
	}
}
