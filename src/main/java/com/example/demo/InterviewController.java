package com.example.demo;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.dto.GenerateQuestionsRequest;
import com.example.demo.dto.GenerateQuestionsResponse;
import com.example.demo.dto.InterviewSessionDetailResponse;
import com.example.demo.dto.InterviewSessionSummaryResponse;
import com.example.demo.dto.SubmitInterviewRequest;

import jakarta.validation.Valid;

/**
 * Authenticated REST API for AI Interview Coach question generation, answer evaluation,
 * and user-owned session history in Cloud Datastore.
 */
@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

	private final InterviewService interviewService;

	public InterviewController(InterviewService interviewService) {
		this.interviewService = interviewService;
	}

	@PostMapping("/questions")
	public ResponseEntity<GenerateQuestionsResponse> generateQuestions(
			@Valid @RequestBody GenerateQuestionsRequest request) {
		return ResponseEntity.ok(interviewService.generateQuestions(request));
	}

	@PostMapping("/sessions")
	public ResponseEntity<InterviewSessionDetailResponse> submitInterview(
			Authentication authentication,
			@Valid @RequestBody SubmitInterviewRequest request) {
		InterviewSessionDetailResponse saved = interviewService.submitAndEvaluate(authentication, request);
		return ResponseEntity.status(HttpStatus.CREATED).body(saved);
	}

	@GetMapping("/sessions")
	public ResponseEntity<List<InterviewSessionSummaryResponse>> listSessions(Authentication authentication) {
		return ResponseEntity.ok(interviewService.listOwnSessions(authentication));
	}

	@GetMapping("/sessions/{id}")
	public ResponseEntity<InterviewSessionDetailResponse> getSession(
			Authentication authentication,
			@PathVariable("id") Long id) {
		return ResponseEntity.ok(interviewService.getOwnSessionDetail(authentication, id));
	}

	@DeleteMapping("/sessions/{id}")
	public ResponseEntity<Void> deleteSession(
			Authentication authentication,
			@PathVariable("id") Long id) {
		interviewService.deleteOwnSession(authentication, id);
		return ResponseEntity.noContent().build();
	}
}
