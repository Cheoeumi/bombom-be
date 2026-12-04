package com.bombom.child;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bombom.auth.User;

import jakarta.persistence.LockModeType;

public interface ChildRepository extends JpaRepository<Child, Long> {

	boolean existsByUserId(Long userId);

	Optional<Child> findFirstByUserIdOrderByIdAsc(Long userId);

	/**
	 * 같은 계정의 아이 등록 요청이 동시에 들어와도 1명만 저장되도록 사용자 행을 잠근다 (SELECT ... FOR UPDATE).
	 * 아이 테이블은 1:N 이라 DB 제약으로 막지 않는다 (DB.md 1장).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :userId")
	Optional<User> lockUser(@Param("userId") Long userId);
}
