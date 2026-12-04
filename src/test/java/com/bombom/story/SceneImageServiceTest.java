package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.bombom.ai.AiCallException;
import com.bombom.ai.ImageAiClient;
import com.bombom.ai.SceneTestImages;
import com.bombom.auth.User;
import com.bombom.auth.UserRepository;
import com.bombom.child.CharacterDescriber;
import com.bombom.child.Child;
import com.bombom.child.ChildRepository;
import com.bombom.child.Fear;
import com.bombom.child.Gender;
import com.bombom.image.Image;
import com.bombom.image.ImageKind;
import com.bombom.image.ImageRepository;

/**
 * 장면 그림 비동기 생성 (#10, 스펙 6-2). 그림 AI는 가짜 응답(mock)으로 바꾼다.
 */
@SpringBootTest
class SceneImageServiceTest {

	@Autowired
	SceneImageService sceneImageService;

	@Autowired
	UserRepository userRepository;

	@Autowired
	ChildRepository childRepository;

	@Autowired
	ImageRepository imageRepository;

	@Autowired
	StoryRepository storyRepository;

	@Autowired
	StoryPageRepository storyPageRepository;

	@MockitoBean
	ImageAiClient imageAiClient;

	@BeforeEach
	void setUp() {
		reset(imageAiClient);
	}

	@Test
	void 모든_쪽_그림을_JPEG로_저장하고_DONE으로_바꾼다() throws Exception {
		Fixture fixture = newStory(true);
		byte[] png = SceneTestImages.png(64, 64);
		when(imageAiClient.generate(anyString(), anyList())).thenReturn(png);

		sceneImageService.generateAll(fixture.storyId()).get(10, TimeUnit.SECONDS);

		List<StoryPage> pages = storyPageRepository.findByStoryIdOrderByPageNoAsc(fixture.storyId());
		assertThat(pages).allSatisfy(page -> {
			assertThat(page.getImageStatus()).isEqualTo(ImageStatus.DONE);
			Image image = imageRepository.findById(page.getImageId()).orElseThrow();
			assertThat(image.getKind()).isEqualTo(ImageKind.SCENE);
			assertThat(image.getContentType()).isEqualTo("image/jpeg");
			assertThat(image.isOwnedBy(fixture.userId())).isTrue();
			assertThat(SceneTestImages.isJpeg(image.getData())).isTrue();
		});
		verify(imageAiClient, times(3)).generate(anyString(), anyList());
	}

	@Test
	void 첫_쪽은_업로드_사진만_나머지는_동행자가_나오는_쪽에만_1쪽_그림을_참고한다() throws Exception {
		Fixture fixture = newStory(true);
		when(imageAiClient.generate(anyString(), anyList())).thenReturn(SceneTestImages.png(64, 64));

		sceneImageService.generateAll(fixture.storyId()).get(10, TimeUnit.SECONDS);

		ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<byte[]>> refs = ArgumentCaptor.forClass(List.class);
		verify(imageAiClient, times(3)).generate(prompts.capture(), refs.capture());

		// 1쪽이 가장 먼저 호출된다: 업로드 사진 1장만, 일관성 문장 없음
		assertThat(refs.getAllValues().get(0)).hasSize(1);
		assertThat(refs.getAllValues().get(0).get(0)).isEqualTo(fixture.uploadData());
		assertThat(prompts.getAllValues().get(0))
			.contains("first scene").contains("reference place photos").doesNotContain("first reference image");
		// 2·3쪽은 병렬이라 순서가 정해져 있지 않으므로 프롬프트로 구분한다
		for (int i = 1; i < 3; i++) {
			String prompt = prompts.getAllValues().get(i);
			List<byte[]> ref = refs.getAllValues().get(i);
			if (prompt.contains("second scene")) {
				// 동행자(엄마)가 나오는 쪽: 1쪽 JPEG + 업로드 사진, 일관성 문장, 엄마는 한 명만
				assertThat(ref).hasSize(2);
				assertThat(SceneTestImages.isJpeg(ref.get(0))).isTrue();
				assertThat(ref.get(1)).isEqualTo(fixture.uploadData());
				assertThat(prompt).contains("first reference image").contains("Draw exactly one mother");
			} else {
				// 아이 혼자인 쪽: 1쪽 그림을 넣지 않는다 (엄마 얼굴이 다른 어른에게 옮겨 가지 않게)
				assertThat(prompt).contains("third scene");
				assertThat(ref).hasSize(1);
				assertThat(ref.get(0)).isEqualTo(fixture.uploadData());
				assertThat(prompt).doesNotContain("first reference image").doesNotContain("mother");
			}
		}
		// 개인정보(아이 이름)는 그림 프롬프트에 들어가지 않는다
		assertThat(prompts.getAllValues()).noneMatch(prompt -> prompt.contains("서준"));
	}

	@Test
	void 직원이_일하는_장면은_동행자를_빼고_1쪽_그림도_참고하지_않는다() throws Exception {
		Fixture fixture = newStory(false);
		Long storyId = fixture.storyId();
		storyPageRepository.save(new StoryPage(storyId, 4, "4쪽 문장", SentenceType.DESCRIPTIVE, "한마디",
			SceneType.CHAIR, "the dentist checks the child's teeth while the mother waits nearby"));
		when(imageAiClient.generate(anyString(), anyList())).thenReturn(SceneTestImages.png(64, 64));

		sceneImageService.generateAll(storyId).get(10, TimeUnit.SECONDS);

		ArgumentCaptor<String> prompts = ArgumentCaptor.forClass(String.class);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<byte[]>> refs = ArgumentCaptor.forClass(List.class);
		verify(imageAiClient, times(4)).generate(prompts.capture(), refs.capture());
		int chair = 0;
		for (int i = 0; i < 4; i++) {
			if (prompts.getAllValues().get(i).contains("checks the child's teeth")) {
				chair = i;
			}
		}
		String prompt = prompts.getAllValues().get(chair);
		// 치과 진료 의자 장면: 엄마를 지우고 치과 의사만 그린다. 1쪽 그림(엄마 얼굴)도 넣지 않는다
		assertThat(prompt).contains("The dentist: a male dentist").doesNotContain("mother waits")
			.doesNotContain("The mother:").doesNotContain("first reference image");
		assertThat(refs.getAllValues().get(chair)).isEmpty();
	}

	@Test
	void 한_쪽이_실패하면_그_쪽만_FAILED이고_나머지는_계속_만든다() throws Exception {
		Fixture fixture = newStory(false);
		when(imageAiClient.generate(anyString(), anyList())).thenReturn(SceneTestImages.png(64, 64));
		when(imageAiClient.generate(argThat(prompt -> prompt.contains("second scene")), anyList()))
			.thenThrow(new AiCallException("timeout"));

		sceneImageService.generateAll(fixture.storyId()).get(10, TimeUnit.SECONDS);

		List<StoryPage> pages = storyPageRepository.findByStoryIdOrderByPageNoAsc(fixture.storyId());
		assertThat(pages).extracting(StoryPage::getImageStatus)
			.containsExactly(ImageStatus.DONE, ImageStatus.FAILED, ImageStatus.DONE);
		assertThat(pages.get(1).getImageId()).isNull();
	}

	@Test
	void 첫_쪽이_실패해도_나머지는_업로드_사진만_참고해_만든다() throws Exception {
		Fixture fixture = newStory(true);
		when(imageAiClient.generate(anyString(), anyList())).thenReturn(SceneTestImages.png(64, 64));
		when(imageAiClient.generate(argThat(prompt -> prompt.contains("first scene")), anyList()))
			.thenThrow(new AiCallException("timeout"));

		sceneImageService.generateAll(fixture.storyId()).get(10, TimeUnit.SECONDS);

		List<StoryPage> pages = storyPageRepository.findByStoryIdOrderByPageNoAsc(fixture.storyId());
		assertThat(pages).extracting(StoryPage::getImageStatus)
			.containsExactly(ImageStatus.FAILED, ImageStatus.DONE, ImageStatus.DONE);
		verify(imageAiClient).generate(argThat(prompt -> prompt.contains("second scene")),
			argThat(list -> list.size() == 1));
	}

	@Test
	void 그림_AI가_JPEG로_바꿀_수_없는_형식을_주면_FAILED() throws Exception {
		Fixture fixture = newStory(false);
		when(imageAiClient.generate(anyString(), anyList())).thenReturn("not-an-image".getBytes());

		sceneImageService.generateAll(fixture.storyId()).get(10, TimeUnit.SECONDS);

		assertThat(storyPageRepository.findByStoryIdOrderByPageNoAsc(fixture.storyId()))
			.extracting(StoryPage::getImageStatus).containsOnly(ImageStatus.FAILED);
	}

	private record Fixture(Long userId, Long storyId, byte[] uploadData) {
	}

	private Fixture newStory(boolean withUpload) {
		User user = userRepository.save(new User("scene-" + UUID.randomUUID() + "@example.com", "hash"));
		Child child = childRepository.save(new Child(user.getId(), "서준", 7, Gender.BOY, "지하철",
			List.of(Fear.SOUND), CharacterDescriber.describe(Gender.BOY, 7)));
		byte[] uploadData = SceneTestImages.png(32, 32);
		List<Long> uploads = withUpload
			? List.of(imageRepository.save(new Image(user.getId(), ImageKind.UPLOAD, "image/png", uploadData)).getId())
			: List.of();
		Story story = storyRepository.save(new Story(child.getId(), "서준이의 치과 가는 날", PlaceType.DENTIST, "하늘치과",
			Companion.MOM, "충치 치료", null, uploads, TextStatus.DONE));
		String[] scenes = {"first scene, the child and the mother", "second scene, the child and the mother",
			"third scene, the child alone"};
		for (int i = 0; i < scenes.length; i++) {
			storyPageRepository.save(new StoryPage(story.getId(), i + 1, (i + 1) + "쪽 문장", SentenceType.DESCRIPTIVE,
				"한마디", i == 2 ? SceneType.FINISH : SceneType.ARRIVE, scenes[i]));
		}
		return new Fixture(user.getId(), story.getId(), uploadData);
	}
}
