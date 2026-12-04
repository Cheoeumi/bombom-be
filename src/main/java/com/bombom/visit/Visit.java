package com.bombom.visit;

import java.time.Instant;
import java.time.LocalDate;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 다녀온 뒤 기록 (DB.md 3-6). 기록 내용이 로그에 찍히지 않도록 toString 을 만들지 않는다.
 */
@Getter
@Entity
@Table(name = "visits")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Visit {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** FK → stories.id */
	@Column(name = "story_id", nullable = false, updatable = false)
	private Long storyId;

	@Column(name = "visited_on", nullable = false)
	private LocalDate visitedOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Feeling feeling;

	@Column(name = "went_well", length = 200)
	private String wentWell;

	@Column(name = "hard_points", length = 200)
	private String hardPoints;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	public Visit(Long storyId, LocalDate visitedOn, Feeling feeling, String wentWell, String hardPoints) {
		this.storyId = storyId;
		this.visitedOn = visitedOn;
		this.feeling = feeling;
		this.wentWell = wentWell;
		this.hardPoints = hardPoints;
	}
}
