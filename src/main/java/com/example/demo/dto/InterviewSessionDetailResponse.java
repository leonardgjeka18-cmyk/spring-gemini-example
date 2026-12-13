package com.example.demo.dto;

import java.time.Instant;
import java.util.List;

/**
 * Full details of a completed practice interview session including questions, answers, AI coaching feedback, and score.
 */
public record InterviewSessionDetailResponse(
		String id,
		String jobTitle,
		String interviewType,
		Integer overallScore,
		String overallFeedback,
		String overallFeedbackHtml,
		List<String> questions,
		List<String> answers,
		List<String> questionFeedback,
		Instant createdAt) {

	public InterviewSessionDetailResponse {
		questions = questions != null ? List.copyOf(questions) : List.of();
		answers = answers != null ? List.copyOf(answers) : List.of();
		questionFeedback = questionFeedback != null ? List.copyOf(questionFeedback) : List.of();
	}

	@Override
	public List<String> questions() {
		return List.copyOf(this.questions);
	}

	@Override
	public List<String> answers() {
		return List.copyOf(this.answers);
	}

	@Override
	public List<String> questionFeedback() {
		return List.copyOf(this.questionFeedback);
	}
}
