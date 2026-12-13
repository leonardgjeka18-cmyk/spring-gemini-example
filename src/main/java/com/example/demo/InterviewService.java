package com.example.demo;

import java.util.List;

import org.springframework.security.core.Authentication;

import com.example.demo.dto.GenerateQuestionsRequest;
import com.example.demo.dto.GenerateQuestionsResponse;
import com.example.demo.dto.InterviewSessionDetailResponse;
import com.example.demo.dto.InterviewSessionSummaryResponse;
import com.example.demo.dto.SubmitInterviewRequest;

/**
 * Operations for generating practice interview questions, evaluating answers,
 * and managing user-owned interview sessions.
 */
public interface InterviewService {

	GenerateQuestionsResponse generateQuestions(GenerateQuestionsRequest request);

	InterviewSessionDetailResponse submitAndEvaluate(
			Authentication authentication,
			SubmitInterviewRequest request);

	List<InterviewSessionSummaryResponse> listOwnSessions(Authentication authentication);

	InterviewSessionDetailResponse getOwnSessionDetail(Authentication authentication, Long sessionId);

	void deleteOwnSession(Authentication authentication, Long sessionId);
}
