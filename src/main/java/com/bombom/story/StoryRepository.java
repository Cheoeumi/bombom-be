// TEMP: 팀원 이슈 #8 담당. 해당 PR 머지 후 정리
package com.bombom.story;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StoryRepository extends JpaRepository<Story, Long> {
}
