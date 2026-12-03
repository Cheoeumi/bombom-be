package com.bombom.story;

import java.util.List;

import com.bombom.child.ChildResponse;

/**
 * 홈 (아이의 책장) 응답 (스펙 4장 GET /api/home).
 * 아이가 아직 없으면 { "child": null, "stories": [] } (에러 아님).
 */
public record HomeResponse(
	ChildResponse child,
	List<HomeStoryResponse> stories
) {

	public static HomeResponse empty() {
		return new HomeResponse(null, List.of());
	}
}
