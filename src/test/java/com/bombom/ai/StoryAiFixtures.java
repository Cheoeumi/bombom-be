package com.bombom.ai;

/**
 * 테스트용 가짜 AI 응답 (CLAUDE.md 7장: AI 호출은 mock 으로 테스트).
 * 서준 · 엄마 · 치과 · 힘들어하는 것 SOUND 조건의 규칙을 모두 통과하는 5쪽 이야기.
 */
public final class StoryAiFixtures {

	public static final String VALID_DENTIST_JSON = """
		{"pages":[
		 {"text":"오늘 서준이는 엄마랑 하늘치과에 가요.","sentenceType":"DESCRIPTIVE","guideLine":"내가 먼저 다녀왔어.","sceneType":"ARRIVE","sceneDesc":"the child and mother arriving at a bright dental clinic"},
		 {"text":"대기실에서 지하철 책을 보며 기다려요.","sentenceType":"HELP","guideLine":"책을 보면 금방이야.","sceneType":"WAIT","sceneDesc":"the child reading a subway book on a sofa"},
		 {"text":"서준이는 큰 의자에 앉아요. 의자가 천천히 기울어요.","sentenceType":"DESCRIPTIVE","guideLine":"의자가 움직여도 괜찮아.","sceneType":"CHAIR","sceneDesc":"the child sitting on a dental chair"},
		 {"text":"윙 하는 소리가 날 수 있어요. 소리가 크면 손을 들어도 돼요.","sentenceType":"HELP","guideLine":"손을 들면 잠깐 멈춰 줘.","sceneType":"TOOL_SOUND","sceneDesc":"the child raising a hand calmly"},
		 {"text":"치료가 끝났어요. 서준이는 정말 잘했어요!","sentenceType":"PRAISE","guideLine":"오늘 정말 잘했어!","sceneType":"FINISH","sceneDesc":"the child smiling with mother"}
		]}
		""";

	/** 마지막 쪽이 FINISH 가 아니고 금지 표현("안 아파")이 있는 응답 */
	public static final String INVALID_JSON = """
		{"pages":[
		 {"text":"서준이는 엄마랑 치과에 가요.","sentenceType":"DESCRIPTIVE","guideLine":"가 보자.","sceneType":"ARRIVE","sceneDesc":"x"},
		 {"text":"하나도 안 아파요.","sentenceType":"FEELING","guideLine":"괜찮아.","sceneType":"TOOL_SOUND","sceneDesc":"x"}
		]}
		""";

	private StoryAiFixtures() {
	}
}
