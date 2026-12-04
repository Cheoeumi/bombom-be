package com.bombom.story;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 홈 책장의 이야기 카드 (스펙 4장 GET /api/home 의 stories[]).
 * createdAt 은 서버 시간대(Asia/Seoul) 기준 날짜(YYYY-MM-DD).
 * coverImageUrl 은 1쪽 그림이 DONE 이고 image_id 가 있을 때만 /api/images/{imageId}, 아니면 null
 * (프런트가 장소별 기본 표지를 보여 줌).
 */
public record HomeStoryResponse(
	Long id,
	String title,
	PlaceType placeType,
	Companion companion,
	LocalDate createdAt,
	int pageCount,
	VisitStatus visitStatus,
	String coverImageUrl
) {

	private static final ZoneId SERVER_ZONE = ZoneId.of("Asia/Seoul");
	private static final String IMAGE_URL_PREFIX = "/api/images/";

	public static HomeStoryResponse of(Story story, long pageCount, Long coverImageId) {
		return new HomeStoryResponse(story.getId(), story.getTitle(), story.getPlaceType(), story.getCompanion(),
			LocalDate.ofInstant(story.getCreatedAt(), SERVER_ZONE), (int)pageCount, story.getVisitStatus(),
			coverImageId == null ? null : IMAGE_URL_PREFIX + coverImageId);
	}
}
