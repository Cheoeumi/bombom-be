package com.bombom.story;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.bombom.auth.User;
import com.bombom.auth.UserRepository;
import com.bombom.child.CharacterDescriber;
import com.bombom.child.Child;
import com.bombom.child.ChildRepository;
import com.bombom.child.Fear;
import com.bombom.child.Gender;

@SpringBootTest
class StaleSceneImageRecoveryTest {

	@Autowired
	StaleSceneImageRecovery recovery;

	@Autowired
	UserRepository userRepository;

	@Autowired
	ChildRepository childRepository;

	@Autowired
	StoryRepository storyRepository;

	@Autowired
	StoryPageRepository storyPageRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Test
	void 서버_시작_시_PENDING_그림만_FAILED로_바꾼다() {
		User user = userRepository.save(new User("recovery-" + UUID.randomUUID() + "@example.com", "hash"));
		Child child = childRepository.save(new Child(user.getId(), "서준", 7, Gender.BOY, null, List.of(Fear.SOUND),
			CharacterDescriber.describe(Gender.BOY, 7)));
		Story story = storyRepository.save(new Story(child.getId(), "서준이의 치과 가는 날", PlaceType.DENTIST, null,
			Companion.MOM, "충치 치료", null, List.of(), TextStatus.DONE));
		StoryPage pending = storyPageRepository.save(new StoryPage(story.getId(), 1, "문장", SentenceType.DESCRIPTIVE,
			"한마디", SceneType.ARRIVE, "scene"));
		StoryPage done = storyPageRepository.save(new StoryPage(story.getId(), 2, "문장", SentenceType.DESCRIPTIVE,
			"한마디", SceneType.FINISH, "scene"));
		jdbcTemplate.update("update story_pages set image_status = 'DONE' where id = ?", done.getId());

		recovery.failStalePendingImages();

		assertThat(storyPageRepository.findById(pending.getId()).orElseThrow().getImageStatus())
			.isEqualTo(ImageStatus.FAILED);
		assertThat(storyPageRepository.findById(done.getId()).orElseThrow().getImageStatus())
			.isEqualTo(ImageStatus.DONE);
	}
}
