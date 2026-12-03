package com.bombom.image;

import java.time.Instant;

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
 * 업로드 사진·장면 그림 (DB.md 3-3). 바이트는 DB(bytea)에 저장한다.
 * 이미지 바이트가 로그에 찍히지 않도록 toString 을 만들지 않는다.
 */
@Getter
@Entity
@Table(name = "images")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Image {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 소유자 확인용 (FK → users.id) */
	@Column(name = "user_id", nullable = false, updatable = false)
	private Long userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10, updatable = false)
	private ImageKind kind;

	@Column(name = "content_type", nullable = false, length = 50, updatable = false)
	private String contentType;

	@Column(nullable = false, updatable = false)
	private byte[] data;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	public Image(Long userId, ImageKind kind, String contentType, byte[] data) {
		this.userId = userId;
		this.kind = kind;
		this.contentType = contentType;
		this.data = data;
	}

	public boolean isOwnedBy(Long userId) {
		return this.userId.equals(userId);
	}
}
