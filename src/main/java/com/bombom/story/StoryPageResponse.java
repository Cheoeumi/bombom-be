package com.bombom.story;

/**
 * 그림책의 한 쪽 (스펙 4장 GET /api/stories/{storyId} 의 pages[]).
 * imageUrl 은 그림이 완성된 쪽(DONE)만 /api/images/{imageId}, 그 외(PENDING·FAILED)는 null.
 */
public record StoryPageResponse(
	int pageNo,
	String text,
	SentenceType sentenceType,
	String guideLine,
	SceneType sceneType,
	ImageStatus imageStatus,
	String imageUrl
) {

	private static final String IMAGE_URL_PREFIX = "/api/images/";

	public static StoryPageResponse from(StoryPage page) {
		return new StoryPageResponse(page.getPageNoValue(), page.getText(), page.getSentenceType(),
			page.getGuideLine(), page.getSceneType(), page.getImageStatus(), imageUrl(page));
	}

	private static String imageUrl(StoryPage page) {
		if (page.getImageStatus() != ImageStatus.DONE || page.getImageId() == null) {
			return null;
		}
		return IMAGE_URL_PREFIX + page.getImageId();
	}
}
