package com.bombom.story;

/**
 * 문장 고치기 응답 (스펙 4장 PATCH /api/stories/{storyId}/pages/{pageNo} 응답 200).
 */
public record StoryPageTextResponse(
	int pageNo,
	String text,
	boolean edited
) {

	public static StoryPageTextResponse from(StoryPage page) {
		return new StoryPageTextResponse(page.getPageNoValue(), page.getText(), page.isEdited());
	}
}
