package com.example.demo.dto;

import java.util.List;

/**
 * Response payload containing the five generated practice questions.
 */
public record GenerateQuestionsResponse(
		String jobTitle,
		String interviewType,
		List<String> questions) {

	public GenerateQuestionsResponse {
		questions = questions != null ? List.copyOf(questions) : List.of();
	}

	@Override
	public List<String> questions() {
		return List.copyOf(this.questions);
	}
}
