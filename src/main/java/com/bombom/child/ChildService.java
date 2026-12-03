package com.bombom.child;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bombom.common.exception.BusinessException;
import com.bombom.common.exception.ErrorCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 아이 프로필 등록·수정 (F-02).
 * 로그에는 childId·userId 만 남긴다. 이름·좋아하는 것 등은 남기지 않는다 (CLAUDE.md 3장 개인정보).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChildService {

	private final ChildRepository childRepository;

	/**
	 * 아이 등록 (POST /api/children). 계정당 1명만 등록할 수 있고, 이미 있으면 CHILD_ALREADY_EXISTS.
	 */
	@Transactional
	public ChildResponse create(Long userId, ChildRequest request) {
		// 동시에 두 번 등록해도 1명만 저장되도록 사용자 행을 잠근 뒤 확인한다
		childRepository.lockUser(userId)
			.orElseThrow(() -> new BusinessException(ErrorCode.AUTH_REQUIRED));
		if (childRepository.existsByUserId(userId)) {
			log.info("아이 중복 등록 시도: userId={}", userId);
			throw new BusinessException(ErrorCode.CHILD_ALREADY_EXISTS);
		}
		Child child = childRepository.save(new Child(userId, normalizeName(request.name()), request.age(),
			request.gender(),
			normalizeLikes(request.likes()), distinct(request.fears()),
			CharacterDescriber.describe(request.gender(), request.age())));
		log.info("아이 등록: childId={}, userId={}", child.getId(), userId);
		return ChildResponse.from(child);
	}

	/**
	 * 아이 정보 수정 (PUT /api/children/{childId}). 없으면 CHILD_NOT_FOUND, 남의 아이면 FORBIDDEN.
	 * 성별·나이가 바뀔 수 있으므로 character_desc 를 다시 만든다.
	 */
	@Transactional
	public ChildResponse update(Long userId, Long childId, ChildRequest request) {
		Child child = getMyChild(userId, childId);
		child.update(normalizeName(request.name()), request.age(), request.gender(), normalizeLikes(request.likes()),
			distinct(request.fears()), CharacterDescriber.describe(request.gender(), request.age()));
		childRepository.flush();
		log.info("아이 정보 수정: childId={}, userId={}", childId, userId);
		return ChildResponse.from(child);
	}

	/**
	 * 내 아이 조회 (소유 확인 포함). 그림책·홈 등 childId 를 받는 기능에서 쓴다.
	 * 없으면 CHILD_NOT_FOUND, 다른 사용자의 아이면 FORBIDDEN.
	 */
	@Transactional(readOnly = true)
	public Child getMyChild(Long userId, Long childId) {
		Child child = childRepository.findById(childId)
			.orElseThrow(() -> new BusinessException(ErrorCode.CHILD_NOT_FOUND));
		if (!child.isOwnedBy(userId)) {
			log.warn("다른 사용자의 아이 접근 시도: childId={}, userId={}", childId, userId);
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}
		return child;
	}

	/**
	 * 계정의 첫 번째 아이 (홈에서 childId 를 생략했을 때). 아직 없으면 빈 값 (에러 아님).
	 */
	@Transactional(readOnly = true)
	public Optional<Child> findFirstChild(Long userId) {
		return childRepository.findFirstByUserIdOrderByIdAsc(userId);
	}

	/** 이름은 앞뒤 공백을 지우고 저장한다 (검증은 ChildRequest 에서 공백을 지운 값으로 한다) */
	private static String normalizeName(String name) {
		return ChildRequest.strip(name);
	}

	/** 좋아하는 것은 앞뒤 공백을 지우고, 선택 입력이므로 비어 있으면 null 로 저장한다 */
	private static String normalizeLikes(String likes) {
		String stripped = ChildRequest.strip(likes);
		return stripped == null || stripped.isEmpty() ? null : stripped;
	}

	/** 같은 코드를 여러 번 보내면 한 번만 저장한다 (보낸 순서 유지) */
	private static List<Fear> distinct(List<Fear> fears) {
		return new ArrayList<>(new LinkedHashSet<>(fears));
	}
}
