package com.bombom.story;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StoryPageRepository extends JpaRepository<StoryPage, Long> {

	/** 이야기별 남은 쪽 수 (#14 홈). 이야기마다 따로 세지 않고 한 번에 모아 센다 */
	@Query("select new com.bombom.story.StoryPageCount(p.storyId, count(p)) from StoryPage p"
		+ " where p.storyId in :storyIds group by p.storyId")
	List<StoryPageCount> countByStoryIds(@Param("storyIds") Collection<Long> storyIds);

	/**
	 * 이야기별 표지 그림 ID (#14 홈). 1쪽 그림이 DONE 이고 image_id 가 있는 이야기만 나온다.
	 * images 는 조인하지 않는다 (images.data 를 읽지 않음, DB.md).
	 */
	@Query("select new com.bombom.story.StoryCoverImage(p.storyId, p.imageId) from StoryPage p"
		+ " where p.storyId in :storyIds and p.pageNo = 1"
		+ " and p.imageStatus = com.bombom.story.ImageStatus.DONE and p.imageId is not null")
	List<StoryCoverImage> findCoverImagesByStoryIds(@Param("storyIds") Collection<Long> storyIds);

	/** 이야기의 쪽을 쪽 번호 오름차순으로. images 는 조인하지 않는다 (image_id 만 읽음) */
	List<StoryPage> findByStoryIdOrderByPageNoAsc(Long storyId);

	/**
	 * 서버가 다시 시작될 때 생성 중이던(PENDING) 그림을 실패로 바꾼다 (#10).
	 * 그림 작업은 메모리에서만 돌기 때문에 재시작 후에는 이어서 끝낼 수 없다.
	 */
	@Modifying
	@Query("update StoryPage p set p.imageStatus = com.bombom.story.ImageStatus.FAILED"
		+ " where p.imageStatus = com.bombom.story.ImageStatus.PENDING")
	int failAllPendingImages();

	/** 문장 고치기 (#12) */
	Optional<StoryPage> findByStoryIdAndPageNo(Long storyId, Short pageNo);
}
