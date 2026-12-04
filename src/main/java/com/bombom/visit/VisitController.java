package com.bombom.visit;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bombom.auth.LoginUser;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 다녀온 뒤 기록 (F-05, S6)
 */
@RestController
@RequiredArgsConstructor
public class VisitController {

	private final VisitService visitService;

	@PostMapping("/api/stories/{storyId}/visits")
	@ResponseStatus(HttpStatus.CREATED)
	public VisitCreateResponse create(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long storyId,
		@Valid @RequestBody VisitCreateRequest request) {
		return visitService.create(loginUser.getId(), storyId, request);
	}
}
