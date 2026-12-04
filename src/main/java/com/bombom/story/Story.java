package com.bombom.story;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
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
 * 이야기 (DB.md 3-4). 소유자는 child → user_id 로 확인한다.
 * 장소 이름·메모가 로그에 찍히지 않도록 toString 을 만들지 않는다.
 */
@Getter
@Entity
@Table(name = "stories")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Story {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** FK → children.id */
	@Column(name = "child_id", nullable = false, updatable = false)
	private Long childId;

	@Column(nullable = false, length = 50)
	private String title;

	@Enumerated(EnumType.STRING)
	@Column(name = "place_type", nullable = false, length = 10)
	private PlaceType placeType;

	@Column(name = "place_name", length = 20)
	private String placeName;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Companion companion;

	@Column(nullable = false, length = 50)
	private String reason;

	@Column(name = "place_notes", length = 200)
	private String placeNotes;

	/** 업로드 사진 ID 배열 (jsonb) */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "upload_image_ids", nullable = false)
	private List<Long> uploadImageIds = new ArrayList<>();

	@Enumerated(EnumType.STRING)
	@Column(name = "text_status", nullable = false, length = 20)
	private TextStatus textStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "visit_status", nullable = false, length = 20)
	private VisitStatus visitStatus = VisitStatus.NOT_VISITED;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	public Story(Long childId, String title, PlaceType placeType, String placeName, Companion companion,
		String reason, String placeNotes, List<Long> uploadImageIds, TextStatus textStatus) {
		this.childId = childId;
		this.title = title;
		this.placeType = placeType;
		this.placeName = placeName;
		this.companion = companion;
		this.reason = reason;
		this.placeNotes = placeNotes;
		this.uploadImageIds = new ArrayList<>(uploadImageIds);
		this.textStatus = textStatus;
	}

	/** 다녀온 뒤 기록을 남김 (#13, F-05). 홈 카드가 '다녀왔어요'로 바뀐다 */
	public void markVisited() {
		this.visitStatus = VisitStatus.VISITED;
	}
}
