package com.bombom.auth;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

	private final AuthenticationManager authenticationManager;

	/**
	 * 이메일·비밀번호를 확인한다. 틀리면 INVALID_CREDENTIALS.
	 */
	public Authentication authenticate(LoginRequest request) {
		try {
			return authenticationManager.authenticate(
				UsernamePasswordAuthenticationToken.unauthenticated(request.email(), request.password()));
		} catch (AuthenticationException e) {
			throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
		}
	}
}
