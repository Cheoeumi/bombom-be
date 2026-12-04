package com.bombom.child;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bombom.auth.LoginUser;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 아이 프로필 등록·수정 (F-02)
 */
@RestController
@RequiredArgsConstructor
public class ChildController {

	private final ChildService childService;

	@PostMapping("/api/children")
	@ResponseStatus(HttpStatus.CREATED)
	public ChildResponse create(@AuthenticationPrincipal LoginUser loginUser,
		@Valid @RequestBody ChildRequest request) {
		return childService.create(loginUser.getId(), request);
	}

	@PutMapping("/api/children/{childId}")
	public ChildResponse update(@AuthenticationPrincipal LoginUser loginUser, @PathVariable Long childId,
		@Valid @RequestBody ChildRequest request) {
		return childService.update(loginUser.getId(), childId, request);
	}
}
