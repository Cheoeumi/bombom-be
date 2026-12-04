// TEMP: 팀원 이슈 #8 담당. 해당 PR 머지 후 정리
package com.bombom.story;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StoryPageRepository extends JpaRepository<StoryPage, Long> {

	/** 이야기의 쪽을 쪽 번호 오름차순으로. images 는 조인하지 않는다 (image_id 만 읽음) */
	List<StoryPage> findByStoryIdOrderByPageNoAsc(Long storyId);

	/** 문장 고치기 (#12) */
	Optional<StoryPage> findByStoryIdAndPageNo(Long storyId, Short pageNo);
}
