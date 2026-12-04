package com.bombom.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.bombom.ai.RuleViolation.Rule;
import com.bombom.child.Fear;
import com.bombom.story.Companion;
import com.bombom.story.PlaceType;

class StoryRuleCheckerTest {

	private final StoryRuleChecker checker = new StoryRuleChecker();

	private static final StoryRuleContext DENTIST_MOM =
		new StoryRuleContext("서준", Companion.MOM, PlaceType.DENTIST, Set.of(Fear.SOUND, Fear.WAITING));

	/** 모든 규칙을 통과하는 치과 이야기 (5쪽) */
	private static List<StoryDraft.Page> validPages() {
		return new ArrayList<>(List.of(
			page("오늘 서준이는 엄마랑 하늘치과에 가요.", "DESCRIPTIVE", "내가 먼저 다녀왔어.", "ARRIVE"),
			page("대기실에서 지하철 책을 보며 기다려요.", "HELP", "기다리는 동안 책을 보면 금방이야.", "WAIT"),
			page("서준이는 큰 의자에 앉아요. 의자가 천천히 기울어요.", "DESCRIPTIVE", "의자가 움직여도 괜찮아.", "CHAIR"),
			page("윙 하는 소리가 날 수 있어요. 소리가 크면 손을 들어도 돼요.", "HELP", "손을 들면 잠깐 멈춰 줘.", "TOOL_SOUND"),
			page("치료가 끝났어요. 서준이는 정말 잘했어요!", "PRAISE", "오늘 정말 잘했어!", "FINISH")));
	}

	private static StoryDraft.Page page(String text, String sentenceType, String guideLine, String sceneType) {
		return new StoryDraft.Page(text, sentenceType, guideLine, sceneType, "scene");
	}

	private List<Rule> rules(List<StoryDraft.Page> pages, StoryRuleContext context) {
		return checker.check(new StoryDraft(pages), context).stream().map(RuleViolation::rule).toList();
	}

	@Test
	void 규칙을_모두_지키면_통과한다() {
		assertThat(checker.check(new StoryDraft(validPages()), DENTIST_MOM)).isEmpty();
	}

	@Test
	void 쪽_수가_5쪽보다_적거나_8쪽보다_많으면_걸린다() {
		List<StoryDraft.Page> four = validPages().subList(1, 5);
		assertThat(rules(four, DENTIST_MOM)).contains(Rule.PAGE_COUNT);

		List<StoryDraft.Page> nine = validPages();
		for (int i = 0; i < 4; i++) {
			nine.add(0, page("서준이는 엄마랑 걸어가요.", "DESCRIPTIVE", "같이 가 보자.", "ARRIVE"));
		}
		assertThat(rules(nine, DENTIST_MOM)).contains(Rule.PAGE_COUNT);
	}

	@Test
	void 한_쪽에_4문장_이상이면_걸린다() {
		List<StoryDraft.Page> pages = validPages();
		pages.set(1, page("기다려요. 책을 봐요. 지하철이 나와요. 재미있어요.", "HELP", "금방이야.", "WAIT"));
		assertThat(rules(pages, DENTIST_MOM)).contains(Rule.SENTENCE_COUNT);
	}

	@Test
	void 문장이_40자를_넘으면_걸린다() {
		List<StoryDraft.Page> pages = validPages();
		pages.set(1, page("대기실에는 의자가 많고 작은 텔레비전도 있고 사람들이 조용히 순서를 기다리고 있어요.", "HELP", "금방이야.", "WAIT"));
		assertThat(rules(pages, DENTIST_MOM)).contains(Rule.SENTENCE_LENGTH);
	}

	@Test
	void 처음이_한마디가_2문장이거나_30자를_넘으면_걸린다() {
		List<StoryDraft.Page> twoSentences = validPages();
		twoSentences.set(1, page("대기실에서 기다려요.", "HELP", "괜찮아. 금방이야.", "WAIT"));
		assertThat(rules(twoSentences, DENTIST_MOM)).contains(Rule.GUIDE_LINE);

		List<StoryDraft.Page> tooLong = validPages();
		tooLong.set(1, page("대기실에서 기다려요.", "HELP", "기다리는 동안 좋아하는 지하철 책을 보면 시간이 정말 금방 지나가.", "WAIT"));
		assertThat(rules(tooLong, DENTIST_MOM)).contains(Rule.GUIDE_LINE);
	}

	@Test
	void 아이_이름이_1개_쪽에만_나오면_걸린다() {
		List<StoryDraft.Page> pages = validPages();
		pages.set(4, page("치료가 끝났어요. 정말 잘했어요!", "PRAISE", "오늘 정말 잘했어!", "FINISH"));
		pages.set(2, page("큰 의자에 앉아요.", "DESCRIPTIVE", "괜찮아.", "CHAIR"));
		assertThat(rules(pages, DENTIST_MOM)).contains(Rule.CHILD_NAME);
	}

	@Test
	void 동행자가_본문에_없으면_걸린다() {
		StoryRuleContext withDad = new StoryRuleContext("서준", Companion.DAD, PlaceType.DENTIST, Set.of());
		assertThat(rules(validPages(), withDad)).containsExactly(Rule.COMPANION);
	}

	@Test
	void 장소와_관련된_힘들어하는_것의_장면이_없으면_걸린다() {
		StoryRuleContext withLight = new StoryRuleContext("서준", Companion.MOM, PlaceType.DENTIST, Set.of(Fear.LIGHT));
		assertThat(rules(validPages(), withLight)).containsExactly(Rule.FEAR_SCENE);
	}

	@Test
	void 장소와_관련_없는_힘들어하는_것은_점검하지_않는다() {
		StoryRuleContext withSmell = new StoryRuleContext("서준", Companion.MOM, PlaceType.DENTIST, Set.of(Fear.SMELL, Fear.CROWD));
		assertThat(checker.check(new StoryDraft(validPages()), withSmell)).isEmpty();
	}

	@Test
	void 금지_표현이_본문이나_처음이_한마디에_있으면_걸린다() {
		List<StoryDraft.Page> inText = validPages();
		inText.set(3, page("서준이는 하나도 안 아파요.", "FEELING", "손을 들면 멈춰 줘.", "TOOL_SOUND"));
		assertThat(rules(inText, DENTIST_MOM)).contains(Rule.FORBIDDEN_PHRASE);

		List<StoryDraft.Page> inGuide = validPages();
		inGuide.set(3, page("윙 하는 소리가 날 수 있어요.", "HELP", "울면 안 돼.", "TOOL_SOUND"));
		assertThat(rules(inGuide, DENTIST_MOM)).contains(Rule.FORBIDDEN_PHRASE);
	}

	@Test
	void 마지막_쪽이_FINISH가_아니면_걸린다() {
		List<StoryDraft.Page> pages = validPages();
		pages.set(4, page("서준이는 엄마 손을 잡고 나가요.", "DESCRIPTIVE", "잘했어!", "ARRIVE"));
		assertThat(rules(pages, DENTIST_MOM)).contains(Rule.LAST_PAGE_FINISH);
	}

	@Test
	void 정의되지_않은_코드_값이면_걸린다() {
		List<StoryDraft.Page> pages = validPages();
		pages.set(1, page("대기실에서 기다려요.", "QUESTION", "금방이야.", "SOFA"));
		assertThat(checker.check(new StoryDraft(pages), DENTIST_MOM))
			.filteredOn(violation -> violation.rule() == Rule.INVALID_CODE)
			.hasSize(2)
			.allMatch(violation -> violation.pageNo() == 2);
	}

	@Test
	void 문장은_마침표_물음표_느낌표로_나눈다() {
		assertThat(StoryRuleChecker.splitSentences("앉아요. 기울어요! 괜찮을까요? 네"))
			.containsExactly("앉아요.", "기울어요!", "괜찮을까요?", "네");
		assertThat(StoryRuleChecker.splitSentences("  ")).isEmpty();
	}
}
