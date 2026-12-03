package com.bombom.story;

import java.util.List;

/**
 * 그림책 조회 응답 (스펙 4장 GET /api/stories/{storyId}). 쪽은 page_no 오름차순.
 */
public record StoryResponse(
	Long id,
	String title,
	String placeName,
	Companion companion,
	VisitStatus visitStatus,
	List<StoryPageResponse> pages
) {

	public static StoryResponse of(Story story, List<StoryPage> pages) {
		return new StoryResponse(story.getId(), story.getTitle(), story.getPlaceName(), story.getCompanion(),
			story.getVisitStatus(), pages.stream().map(StoryPageResponse::from).toList());
	}
}
