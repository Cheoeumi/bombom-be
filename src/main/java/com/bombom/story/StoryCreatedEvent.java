package com.bombom.story;

/**
 * 이야기 문장이 저장됨. 커밋된 뒤 장면 그림 비동기 생성(#10)을 시작하는 데 쓴다.
 */
public record StoryCreatedEvent(Long storyId) {
}
