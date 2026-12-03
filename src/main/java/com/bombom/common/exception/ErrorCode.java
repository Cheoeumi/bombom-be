package com.bombom.common.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 에러 코드 13개 (CLAUDE.md 4장). 새 코드가 필요하면 CLAUDE.md 표에 먼저 추가한다.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

	// 공통
	VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "입력값을 다시 확인해 주세요."),
	AUTH_REQUIRED(HttpStatus.UNAUTHORIZED, "로그인이 필요해요."),
	FORBIDDEN(HttpStatus.FORBIDDEN, "접근할 수 없어요."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "잠시 후 다시 시도해 주세요."),

	// 인증
	EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 사용 중인 이메일이에요."),
	INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 맞지 않아요."),

	// 아이
	CHILD_ALREADY_EXISTS(HttpStatus.CONFLICT, "이미 등록된 아이가 있어요."),
	CHILD_NOT_FOUND(HttpStatus.NOT_FOUND, "아이 정보를 찾을 수 없어요."),

	// 이야기
	STORY_NOT_FOUND(HttpStatus.NOT_FOUND, "이야기를 찾을 수 없어요."),
	LAST_PAGE_CANNOT_DELETE(HttpStatus.BAD_REQUEST, "마지막 한 쪽은 뺄 수 없어요."),
	AI_TEXT_FAILED(HttpStatus.BAD_GATEWAY, "이야기를 만들지 못했어요. 다시 만들어 주세요."),

	// 이미지
	IMAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "이미지를 찾을 수 없어요."),
	IMAGE_INVALID(HttpStatus.BAD_REQUEST, "jpg, png 형식의 1MB 이하 사진만 올릴 수 있어요.");

	private final HttpStatus status;
	private final String message;
}
