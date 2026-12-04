package com.bombom.ai;

/**
 * 규칙 점검에서 걸린 항목. 재생성 프롬프트에 "무엇을 고쳐야 하는지" 알려 주는 데도 쓴다.
 *
 * @param rule   어긴 규칙
 * @param pageNo 문제가 된 쪽 번호 (1부터). 이야기 전체에 대한 규칙이면 null
 * @param detail 사람이 읽을 수 있는 설명
 */
public record RuleViolation(Rule rule, Integer pageNo, String detail) {

	public enum Rule {
		PAGE_COUNT,
		SENTENCE_COUNT,
		SENTENCE_LENGTH,
		GUIDE_LINE,
		CHILD_NAME,
		COMPANION,
		FEAR_SCENE,
		FORBIDDEN_PHRASE,
		LAST_PAGE_FINISH,
		INVALID_CODE
	}

	static RuleViolation story(Rule rule, String detail) {
		return new RuleViolation(rule, null, detail);
	}

	static RuleViolation page(Rule rule, int pageNo, String detail) {
		return new RuleViolation(rule, pageNo, detail);
	}
}
