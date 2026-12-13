package com.example.demo.dto;

import java.time.Instant;

/**
 * Summary item for listing an authenticated user's past practice interview sessions.
 */
public record InterviewSessionSummaryResponse(
		String id,
		String jobTitle,
		String interviewType,
		Integer overallScore,
		Instant createdAt) {
}
