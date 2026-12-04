package com.bombom.ai;

/**
 * AI 호출이 재시도 후에도 실패함. 메시지에 키·프롬프트를 넣지 않는다.
 */
public class AiCallException extends RuntimeException {

	public AiCallException(String message) {
		super(message);
	}

	public AiCallException(String message, Throwable cause) {
		super(message, cause);
	}
}
