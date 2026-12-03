package com.bombom.auth;

import java.io.Serializable;
import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import lombok.Getter;

/**
 * 세션에 저장되는 로그인 사용자. 다른 API에서는 @AuthenticationPrincipal LoginUser 로 받는다.
 */
@Getter
public class LoginUser implements UserDetails, Serializable {

	private final Long id;
	private final String email;
	private final String passwordHash;

	public LoginUser(User user) {
		this.id = user.getId();
		this.email = user.getEmail();
		this.passwordHash = user.getPasswordHash();
	}

	@Override
	public Collection<? extends GrantedAuthority> getAuthorities() {
		return List.of();
	}

	@Override
	public String getUsername() {
		return email;
	}

	@Override
	public String getPassword() {
		return passwordHash;
	}
}
