package com.bombom.story;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.bombom.auth.LoginUser;

import lombok.RequiredArgsConstructor;

/**
 * 그림책 조회 (F-04, S5)
 */
@RestController
@RequiredArgsConstructor
public class StoryQueryController {

	private final StoryQueryService storyQueryService;

	@GetMapping("/api/stories/{storyId}")
	public StoryResponse getStory(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long storyId) {
		return storyQueryService.getStory(loginUser.getId(), storyId);
	}
}
