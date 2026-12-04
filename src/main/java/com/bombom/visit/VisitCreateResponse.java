package com.bombom.visit;

import com.bombom.story.VisitStatus;

/**
 * POST /api/stories/{storyId}/visits 응답 201 (스펙 4장): { "id": 5, "storyVisitStatus": "VISITED" }
 */
public record VisitCreateResponse(Long id, VisitStatus storyVisitStatus) {
}
