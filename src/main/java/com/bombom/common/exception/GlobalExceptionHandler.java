package com.bombom.common.exception;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {
		return toResponse(e.getErrorCode(), List.of());
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
		List<ErrorResponse.FieldError> fieldErrors = e.getBindingResult().getFieldErrors().stream()
			.map(error -> new ErrorResponse.FieldError(error.getField(), error.getDefaultMessage()))
			.toList();
		return toResponse(ErrorCode.VALIDATION_FAILED, fieldErrors);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ErrorResponse> handleNotReadable(HttpMessageNotReadableException e) {
		return toResponse(ErrorCode.VALIDATION_FAILED, List.of());
	}

	/** 경로·쿼리 값의 형식 오류 (예: /api/stories/1/pages/abc) → 400 VALIDATION_FAILED. 없으면 아래 Exception 처리로 500 이 됨 */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
		return toResponse(ErrorCode.VALIDATION_FAILED, List.of());
	}

	/** multipart 크기 한도(spring.servlet.multipart)를 넘은 업로드 → 400 IMAGE_INVALID */
	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException e) {
		return toResponse(ErrorCode.IMAGE_INVALID, List.of());
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
		// Spring MVC 표준 예외
		// - 없는 경로(404), 지원하지 않는 메서드(405): 원래 상태 코드만 돌려준다 (해당하는 에러 코드가 13개 안에 없음)
		// - 그 밖의 요청 오류(Content-Type 오류 415, 파라미터 누락·형식 오류 400 등): 400 VALIDATION_FAILED
		if (e instanceof org.springframework.web.ErrorResponse springError) {
			int status = springError.getStatusCode().value();
			if (status == 404 || status == 405) {
				return ResponseEntity.status(status).build();
			}
			if (springError.getStatusCode().is4xxClientError()) {
				return toResponse(ErrorCode.VALIDATION_FAILED, List.of());
			}
		}
		log.error("처리하지 못한 예외", e);
		return toResponse(ErrorCode.INTERNAL_ERROR, List.of());
	}

	private ResponseEntity<ErrorResponse> toResponse(ErrorCode errorCode, List<ErrorResponse.FieldError> fieldErrors) {
		return ResponseEntity.status(errorCode.getStatus()).body(ErrorResponse.of(errorCode, fieldErrors));
	}
}
