package com.bombom.child;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * POST /api/children, PUT /api/children/{childId} 요청 (스펙 4장, F-02 입력 조건).
 * 성별·fears 코드가 스펙 3장 값이 아니면 JSON 변환 단계에서 400 VALIDATION_FAILED.
 */
public record ChildRequest(
	@NotBlank(message = "이름을 입력해 주세요.")
	@Size(max = 10, message = "이름은 10자 이내로 입력해 주세요.")
	String name,

	@NotNull(message = "나이를 입력해 주세요.")
	@Min(value = 1, message = "나이는 1~18 사이로 입력해 주세요.")
	@Max(value = 18, message = "나이는 1~18 사이로 입력해 주세요.")
	Integer age,

	@NotNull(message = "성별을 골라 주세요.")
	Gender gender,

	@Size(max = 50, message = "좋아하는 것은 50자 이내로 입력해 주세요.")
	String likes,

	@NotEmpty(message = "미리 알려 줄 것을 1개 이상 골라 주세요.")
	List<@NotNull(message = "미리 알려 줄 것을 다시 골라 주세요.") Fear> fears
) {

	/**
	 * 이름·좋아하는 것의 앞뒤 공백을 지운 뒤 검증한다.
	 * 그래서 공백을 지우고 비거나 10자를 넘는 이름도 같은 VALIDATION_FAILED(fieldErrors: name)가 된다.
	 */
	public ChildRequest {
		name = strip(name);
		likes = strip(likes);
	}

	static String strip(String value) {
		return value == null ? null : value.strip();
	}
}
