package com.bombom.ai;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ClassPathResource;

/**
 * src/main/resources/prompts/ 의 프롬프트 파일을 읽는다 (CLAUDE.md 5장: 프롬프트를 코드에 하드코딩하지 않음).
 * 파일 안의 {{name}} 자리를 값으로 바꾼다. # 으로 시작하는 줄은 설명이라 빼고 읽는다.
 */
public final class PromptTemplates {

	private PromptTemplates() {
	}

	public static String load(String fileName) {
		try (InputStream in = new ClassPathResource("prompts/" + fileName).getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
				.filter(line -> !line.startsWith("#"))
				.reduce((a, b) -> a + "\n" + b)
				.orElse("")
				.strip();
		} catch (IOException e) {
			throw new IllegalStateException("프롬프트 파일을 읽지 못했습니다: " + fileName, e);
		}
	}

	/** 한 줄에 하나씩 적힌 목록 파일 (빈 줄·# 줄 제외) */
	public static List<String> loadLines(String fileName) {
		return load(fileName).lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
	}

	public static String fill(String template, Map<String, String> values) {
		String result = template;
		for (Map.Entry<String, String> entry : values.entrySet()) {
			result = result.replace("{{" + entry.getKey() + "}}", entry.getValue() == null ? "" : entry.getValue());
		}
		return result;
	}
}
