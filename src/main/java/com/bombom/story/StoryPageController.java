package com.bombom.story;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.bombom.auth.LoginUser;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 문장 고치기·쪽 빼기 (F-04, S5)
 */
@RestController
@RequiredArgsConstructor
public class StoryPageController {

	private final StoryPageService storyPageService;

	@PatchMapping("/api/stories/{storyId}/pages/{pageNo}")
	public StoryPageTextResponse editText(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long storyId,
		@PathVariable int pageNo, @Valid @RequestBody StoryPageTextRequest request) {
		return storyPageService.editText(loginUser.getId(), storyId, pageNo, request.text());
	}

	/** 응답은 쪽을 뺀 뒤의 이야기 전체 (GET /api/stories/{storyId} 와 같은 형식, 200) */
	@DeleteMapping("/api/stories/{storyId}/pages/{pageNo}")
	public StoryResponse deletePage(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long storyId,
		@PathVariable int pageNo) {
		return storyPageService.deletePage(loginUser.getId(), storyId, pageNo);
	}
}
