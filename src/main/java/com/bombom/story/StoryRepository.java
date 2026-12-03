// TEMP: 팀원 이슈 #8 담당. 해당 PR 머지 후 정리
package com.bombom.story;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface StoryRepository extends JpaRepository<Story, Long> {

	/**
	 * 문장 고치기·쪽 빼기(#12)용. 이야기 행을 잠가 같은 이야기의 고치기·빼기가 순서대로 실행되게 한다
	 * (2쪽짜리 이야기에서 두 빼기 요청이 동시에 와도 마지막 1쪽은 남는다).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select s from Story s where s.id = :id")
	Optional<Story> findByIdForUpdate(@Param("id") Long id);

	/** 홈 책장 (#14, F-06). 최신순(created_at 내림차순, 같으면 id 내림차순). idx_stories_child_id_created_at 사용 */
	List<Story> findByChildIdOrderByCreatedAtDescIdDesc(Long childId);
}
