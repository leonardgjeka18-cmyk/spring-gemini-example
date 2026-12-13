package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to generate five interview practice questions for a target role.
 */
public record GenerateQuestionsRequest(
		@NotBlank(message = "Job title is required")
		@Size(max = 150, message = "Job title must be 150 characters or fewer")
		String jobTitle,
		@Size(max = 30, message = "Interview type must be 30 characters or fewer")
		String interviewType) {
}
