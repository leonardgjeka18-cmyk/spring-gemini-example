package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.google.genai.common.GoogleGenAiThinkingLevel;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.resource.NoResourceFoundException;



import com.example.demo.dto.GenerateQuestionsRequest;
import com.example.demo.dto.GenerateQuestionsResponse;
import com.example.demo.dto.InterviewSessionDetailResponse;
import com.example.demo.dto.SubmitInterviewRequest;

import com.example.demo.exception.GlobalExceptionHandler;

class DemoApplicationTests {

	private ChatModel chatModel;
	private UserRepository userRepository;
	private InterviewSessionRepository sessionRepository;
	private BackendService backendService;
	private UserAccountService userAccountService;
	private InterviewCoachService interviewCoachService;


	@BeforeEach
	void setUp() {
		chatModel = Mockito.mock(ChatModel.class);
		userRepository = Mockito.mock(UserRepository.class);
		sessionRepository = Mockito.mock(InterviewSessionRepository.class);
		backendService = new BackendService();
		userAccountService = new UserAccountService(userRepository, new BCryptPasswordEncoder());
		interviewCoachService = new InterviewCoachService(chatModel, sessionRepository, userAccountService, backendService);

	}

	// =========================================================================
	// BackendService Tests
	// =========================================================================

	@Test
	void renderMarkdownToHtmlHandlesBlankAndValidMarkdown() {
		assertThat(backendService.renderMarkdownToHtml(null)).isEmpty();
		assertThat(backendService.renderMarkdownToHtml("   ")).isEmpty();
		assertThat(backendService.renderMarkdownToHtml("**Bold**")).isEqualTo("<p><strong>Bold</strong></p>\n");
	}

	// =========================================================================
	// AiController & GlobalExceptionHandler Tests
	// =========================================================================

	// =========================================================================
	// InterviewCoachService Unit Tests
	// =========================================================================

	@Test
	void generateQuestionsReturnsExactlyFiveQuestionsAndDefaultsBlankTypeToGeneral() {
		String jsonPayload = """
				{
				  "questions": [
				    "Question 1?",
				    "Question 2?",
				    "Question 3?",
				    "Question 4?",
				    "Question 5?",
				    "Extra Question 6?"
				  ]
				}
				""";
		ChatResponse mockResponse = new ChatResponse(List.of(new Generation(new AssistantMessage(jsonPayload))));
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		GenerateQuestionsResponse result = interviewCoachService.generateQuestions(
				new GenerateQuestionsRequest("  Java Developer  ", " "));

		assertThat(result.jobTitle()).isEqualTo("Java Developer");
		assertThat(result.interviewType()).isEqualTo("GENERAL");
		assertThat(result.questions()).hasSize(5);
		assertThat(result.questions()).containsExactly(
				"Question 1?", "Question 2?", "Question 3?", "Question 4?", "Question 5?");
	}

	@Test
	void generateQuestionsSupportsNumberedFallbackAndRejectsInvalidType() {
		String numberedText = """
				1. Tell me about a system you designed.
				2. How do you debug concurrency issues?
				3. Explain database indexing.
				""";
		ChatResponse mockResponse = new ChatResponse(List.of(new Generation(new AssistantMessage(numberedText))));
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		GenerateQuestionsResponse result = interviewCoachService.generateQuestions(
				new GenerateQuestionsRequest("Backend Engineer", "technical"));

		assertThat(result.interviewType()).isEqualTo("TECHNICAL");
		assertThat(result.questions()).hasSize(5);
		assertThat(result.questions().get(0)).isEqualTo("Tell me about a system you designed.");

		assertThatThrownBy(() -> interviewCoachService.generateQuestions(
				new GenerateQuestionsRequest("Backend Engineer", "invalid_type")))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("Invalid interview type");
	}

	@Test
	void submitAndEvaluatePersistsInterviewSessionUnderAuthenticatedUser() {
		User user = new User();
		user.setId(42L);
		user.setUsername("sample_candidate");
		when(userRepository.findByUsername("sample_candidate")).thenReturn(Optional.of(user));

		String evalJson = """
				```json
				{
				  "overallScore": 88,
				  "overallFeedback": "### Strengths\\nClear examples and structured reasoning.",
				  "questionFeedback": ["Note 1", "Note 2", "Note 3", "Note 4", "Note 5"]
				}
				```
				""";
		when(chatModel.call(any(Prompt.class)))
				.thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(evalJson)))));
		when(sessionRepository.save(any(InterviewSession.class))).thenAnswer(invocation -> {
			InterviewSession s = invocation.getArgument(0);
			s.setId(9001L);
			return s;
		});

		Authentication auth = new TestingAuthenticationToken("sample_candidate", null, "ROLE_USER");
		auth.setAuthenticated(true);

		SubmitInterviewRequest request = new SubmitInterviewRequest(
				"Software Engineer",
				"MIXED",
				List.of("Q1", "Q2", "Q3", "Q4", "Q5"),
				List.of("A1", "A2", "A3", "A4", "A5"));

		InterviewSessionDetailResponse response = interviewCoachService.submitAndEvaluate(auth, request);

		assertThat(response.id()).isEqualTo("9001");
		assertThat(response.jobTitle()).isEqualTo("Software Engineer");
		assertThat(response.interviewType()).isEqualTo("MIXED");
		assertThat(response.overallScore()).isEqualTo(88);
		assertThat(response.overallFeedbackHtml()).contains("<h3>Strengths</h3>");
		assertThat(response.questions()).hasSize(5);
		assertThat(response.answers()).hasSize(5);
		assertThat(response.questionFeedback()).containsExactly("Note 1", "Note 2", "Note 3", "Note 4", "Note 5");
		assertThat(response.createdAt()).isNotNull();

		ArgumentCaptor<InterviewSession> captor = ArgumentCaptor.forClass(InterviewSession.class);
		verify(sessionRepository).save(captor.capture());
		assertThat(captor.getValue().getUserId()).isEqualTo(42L);
	}

	@Test
	void getOwnSessionDetailRejectsNonOwner() {
		User otherUser = new User();
		otherUser.setId(99L);
		otherUser.setUsername("other_candidate");
		when(userRepository.findByUsername("other_candidate")).thenReturn(Optional.of(otherUser));

		InterviewSession session = new InterviewSession();
		session.setId(555L);
		session.setUserId(42L);
		session.setJobTitle("Product Manager");
		session.setCreatedAt(Instant.now());
		when(sessionRepository.findById(555L)).thenReturn(Optional.of(session));

		Authentication otherAuth = new TestingAuthenticationToken("other_candidate", null, "ROLE_USER");
		otherAuth.setAuthenticated(true);

		assertThatThrownBy(() -> interviewCoachService.getOwnSessionDetail(otherAuth, 555L))
				.isInstanceOf(AccessDeniedException.class)
				.hasMessageContaining("do not have access");
	}

	@Test
	void globalExceptionHandlerReturns404ForNoResourceFoundException() {
		GlobalExceptionHandler handler = new GlobalExceptionHandler();
		NoResourceFoundException ex = new NoResourceFoundException(HttpMethod.GET, "/nonexistent.ico", "/nonexistent.ico");

		ProblemDetail problem = handler.handleNoResourceFound(ex);
		assertThat(problem.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
		assertThat(problem.getTitle()).isEqualTo("Not Found");
	}

	// =========================================================================
	// DTO & Application Initialization Tests
	// =========================================================================

	@Test
	void demoApplicationSetsOtelSystemProperties() {
		DemoApplication app = new DemoApplication();
		assertThat(app).isNotNull();
		assertThat(System.getProperty("otel.sdk.disabled")).isEqualTo("true");
		assertThat(System.getProperty("otel.metrics.exporter")).isEqualTo("none");
		assertThat(System.getProperty("otel.traces.exporter")).isEqualTo("none");
		assertThat(System.getProperty("otel.logs.exporter")).isEqualTo("none");
	}
}
