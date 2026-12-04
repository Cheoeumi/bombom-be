package com.bombom.ai;

import java.time.LocalDate;

import com.bombom.visit.Feeling;

/**
 * 문장 프롬프트에 넣는 지난번 방문 기록 (스펙 6-1 프롬프트 구성 3, F-05).
 */
public record RecentVisit(LocalDate visitedOn, Feeling feeling, String wentWell, String hardPoints) {
}
