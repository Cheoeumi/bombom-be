package com.bombom.story;

import org.hibernate.annotations.DynamicUpdate;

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
 * @DynamicUpdate: 바뀐 컬럼만 UPDATE 한다. 문장 고치기(text·edited)·번호 당기기(page_no)가
 * 비동기 그림 작업이 그사이 커밋한 image_id·image_status 를 읽어 둔 옛 값으로 덮어쓰지 않게 한다 (#12).
 */
@Getter
@Entity
@DynamicUpdate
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

	/** 문장 고치기 (#12, F-04). 본문만 바꾸고 장면 그림·한마디·유형·장면 종류는 그대로 둔다 */
	public void editText(String text) {
		this.text = text;
		this.edited = true;
	}

	/** 장면 그림 완성 (#10, F-03). image_id·image_status 만 바꾼다 (@DynamicUpdate) */
	public void markImageDone(Long imageId) {
		this.imageId = imageId;
		this.imageStatus = ImageStatus.DONE;
	}

	/** 장면 그림 생성 실패 (#10). 화면은 기본 일러스트를 보여 준다 */
	public void markImageFailed() {
		this.imageStatus = ImageStatus.FAILED;
	}

	/** 쪽 빼기 후 번호 당기기 (#12, F-04) */
	public void changePageNo(int pageNo) {
		this.pageNo = (short)pageNo;
	}
}
