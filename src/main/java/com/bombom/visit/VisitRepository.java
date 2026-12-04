package com.bombom.visit;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bombom.story.PlaceType;

public interface VisitRepository extends JpaRepository<Visit, Long> {

	/**
	 * 같은 아이·같은 장소 종류 이야기의 최근 방문 기록 (F-05 반영). 다녀온 날 최신순, 같은 날이면 나중에 남긴 것부터.
	 * idx_stories_child_id_place_type, idx_visits_story_id 사용
	 */
	@Query("select v from Visit v, com.bombom.story.Story s"
		+ " where v.storyId = s.id and s.childId = :childId and s.placeType = :placeType"
		+ " order by v.visitedOn desc, v.id desc")
	List<Visit> findRecent(@Param("childId") Long childId, @Param("placeType") PlaceType placeType,
		Pageable pageable);
}
