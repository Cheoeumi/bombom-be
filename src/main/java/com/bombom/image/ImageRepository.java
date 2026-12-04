package com.bombom.image;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImageRepository extends JpaRepository<Image, Long> {

	/** 이미지의 소유자·종류만 읽는다 (data 바이트는 읽지 않음). 이야기 생성 시 업로드 사진 확인용 */
	@Query("select new com.bombom.image.ImageOwner(i.id, i.userId, i.kind) from Image i where i.id in :ids")
	List<ImageOwner> findOwnersByIds(@Param("ids") Collection<Long> ids);
}
