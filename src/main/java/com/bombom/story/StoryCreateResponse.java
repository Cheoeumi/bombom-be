package com.bombom.story;

import java.util.List;

/**
 * POST /api/stories 응답 201 (스펙 4장). 그림은 모두 PENDING 으로 시작한다.
 */
public record StoryCreateResponse(
	Long id,
	String title,
	TextStatus textStatus,
	List<StoryPageResponse> pages
) {

	public static StoryCreateResponse of(Story story, List<StoryPage> pages) {
		return new StoryCreateResponse(story.getId(), story.getTitle(), story.getTextStatus(),
			pages.stream().map(StoryPageResponse::from).toList());
	}
}
