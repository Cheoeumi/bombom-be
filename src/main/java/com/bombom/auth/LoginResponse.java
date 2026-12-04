package com.bombom.auth;

public record LoginResponse(Long id, String email) {

	public static LoginResponse from(LoginUser loginUser) {
		return new LoginResponse(loginUser.getId(), loginUser.getEmail());
	}
}
