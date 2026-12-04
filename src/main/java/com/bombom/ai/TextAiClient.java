package com.bombom.ai;

import java.util.List;

/**
 * 문장 생성 AI. 테스트에서는 가짜 구현(mock)으로 바꾼다 (CLAUDE.md 7장).
 */
public interface TextAiClient {

	/**
	 * 대화를 보내고 모델의 답(JSON 문자열)을 받는다. 실패하면 1회 재시도하고, 그래도 실패하면 {@link AiCallException}.
	 */
	String chat(List<ChatMessage> messages);

	record ChatMessage(String role, String content) {

		public static ChatMessage system(String content) {
			return new ChatMessage("system", content);
		}

		public static ChatMessage user(String content) {
			return new ChatMessage("user", content);
		}

		public static ChatMessage assistant(String content) {
			return new ChatMessage("assistant", content);
		}
	}
}
