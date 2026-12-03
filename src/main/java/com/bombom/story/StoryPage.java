// TEMP: 팀원 이슈 #8 담당. 해당 PR 머지 후 정리
package com.bombom.story;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 이야기의 쪽 (DB.md 3-5). 장면 그림은 images 를 image_id 로만 가리킨다 (바이트를 함께 읽지 않음).
 * 본문이 로그에 찍히지 않도록 toString 을 만들지 않는다.
 */
@Getter
@Entity
@Table(name = "story_pages")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoryPage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** FK → stories.id */
	@Column(name = "story_id", nullable = false, updatable = false)
	private Long storyId;

	@Column(name = "page_no", nullable = false)
	private Short pageNo;

	@Column(nullable = false, columnDefinition = "text")
	private String text;

	@Enumerated(EnumType.STRING)
	@Column(name = "sentence_type", nullable = false, length = 20)
	private SentenceType sentenceType;

	@Column(name = "guide_line", nullable = false, length = 100)
	private String guideLine;

	@Enumerated(EnumType.STRING)
	@Column(name = "scene_type", nullable = false, length = 20)
	private SceneType sceneType;

	@Column(name = "scene_desc", nullable = false, columnDefinition = "text")
	private String sceneDesc;

	/** FK → images.id, 그림이 생기기 전에는 null */
	@Column(name = "image_id")
	private Long imageId;

	@Enumerated(EnumType.STRING)
	@Column(name = "image_status", nullable = false, length = 10)
	private ImageStatus imageStatus = ImageStatus.PENDING;

	@Column(nullable = false)
	private boolean edited = false;

	public StoryPage(Long storyId, int pageNo, String text, SentenceType sentenceType, String guideLine,
		SceneType sceneType, String sceneDesc) {
		this.storyId = storyId;
		this.pageNo = (short)pageNo;
		this.text = text;
		this.sentenceType = sentenceType;
		this.guideLine = guideLine;
		this.sceneType = sceneType;
		this.sceneDesc = sceneDesc;
	}

	public int getPageNoValue() {
		return pageNo;
	}
}
