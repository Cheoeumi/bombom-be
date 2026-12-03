package com.bombom.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 회원가입 기능 전까지 쓸 관리자 계정을 서버 시작 시 한 번 만들어 둔다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminAccountInitializer implements ApplicationRunner {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	@Value("${bombom.admin.email:}")
	private String email;

	@Value("${bombom.admin.password:}")
	private String password;

	@Override
	public void run(ApplicationArguments args) {
		if (!StringUtils.hasText(email) || !StringUtils.hasText(password) || userRepository.existsByEmail(email)) {
			return;
		}
		User admin = userRepository.save(new User(email, passwordEncoder.encode(password)));
		log.info("관리자 계정 생성: userId={}", admin.getId());
	}
}
