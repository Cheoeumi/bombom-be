package com.bombom.common.exception;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 실패 응답 형식 (CLAUDE.md 4장).
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ErrorResponse(
	String code,
	String message,
	List<FieldError> fieldErrors
) {

	public record FieldError(String field, String message) {
	}

	public static ErrorResponse of(ErrorCode errorCode) {
		return new ErrorResponse(errorCode.name(), errorCode.getMessage(), List.of());
	}

	public static ErrorResponse of(ErrorCode errorCode, List<FieldError> fieldErrors) {
		return new ErrorResponse(errorCode.name(), errorCode.getMessage(), fieldErrors);
	}
}
