package com.example.demo.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload submitting answers to the five interview questions for coaching feedback and persistence.
 */
public record SubmitInterviewRequest(
		@NotBlank(message = "Job title is required")
		@Size(max = 150, message = "Job title must be 150 characters or fewer")
		String jobTitle,
		@Size(max = 30, message = "Interview type must be 30 characters or fewer")
		String interviewType,
		@NotNull(message = "Questions are required")
		@Size(min = 5, max = 5, message = "Exactly 5 questions are required")
		List<@NotBlank(message = "Each question must not be blank") @Size(max = 1000, message = "Question must be 1000 characters or fewer") String> questions,
		@NotNull(message = "Answers are required")
		@Size(min = 5, max = 5, message = "Exactly 5 answers are required")
		List<@NotBlank(message = "Please answer all 5 questions") @Size(max = 5000, message = "Answer must be 5000 characters or fewer") String> answers) {

	public SubmitInterviewRequest {
		questions = questions != null ? List.copyOf(questions) : List.of();
		answers = answers != null ? List.copyOf(answers) : List.of();
	}

	@Override
	public List<String> questions() {
		return List.copyOf(this.questions);
	}

	@Override
	public List<String> answers() {
		return List.copyOf(this.answers);
	}
}
