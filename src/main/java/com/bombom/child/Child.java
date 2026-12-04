package com.bombom.child;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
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
 * 아이 프로필 (DB.md 3-2). 이름이 로그에 찍히지 않도록 toString 을 만들지 않는다.
 * 실명·얼굴 사진·진단명 필드는 두지 않는다 (CLAUDE.md 3장 개인정보).
 */
@Getter
@Entity
@Table(name = "children")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Child {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 소유자 확인용 (FK → users.id) */
	@Column(name = "user_id", nullable = false, updatable = false)
	private Long userId;

	/** 부르는 이름 (실명 아님) */
	@Column(nullable = false, length = 10)
	private String name;

	@Column(nullable = false)
	private Short age;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private Gender gender;

	@Column(length = 50)
	private String likes;

	/** 미리 알려 줄 것 코드 배열 (jsonb) */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private List<Fear> fears = new ArrayList<>();

	/** 서버가 만든 영어 캐릭터 설명 (모든 장면 그림에 사용) */
	@Column(name = "character_desc", nullable = false, columnDefinition = "text")
	private String characterDesc;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@LastModifiedDate
	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	public Child(Long userId, String name, int age, Gender gender, String likes, List<Fear> fears,
		String characterDesc) {
		this.userId = userId;
		apply(name, age, gender, likes, fears, characterDesc);
	}

	public void update(String name, int age, Gender gender, String likes, List<Fear> fears, String characterDesc) {
		apply(name, age, gender, likes, fears, characterDesc);
	}

	private void apply(String name, int age, Gender gender, String likes, List<Fear> fears, String characterDesc) {
		this.name = name;
		this.age = (short)age;
		this.gender = gender;
		this.likes = likes;
		this.fears = new ArrayList<>(fears);
		this.characterDesc = characterDesc;
	}

	public int getAgeValue() {
		return age;
	}

	public boolean isOwnedBy(Long userId) {
		return this.userId.equals(userId);
	}
}
