package com.bombom.image;

/** 이미지 ID·소유자·종류 (바이트 없이) */
public record ImageOwner(Long id, Long userId, ImageKind kind) {
}
