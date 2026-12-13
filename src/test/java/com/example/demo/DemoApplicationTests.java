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

import com.example.demo.dto.AiResponse;
import com.example.demo.dto.ChatMessage;
import com.example.demo.dto.ChatRequest;
import com.example.demo.dto.GenerateQuestionsRequest;
import com.example.demo.dto.GenerateQuestionsResponse;
import com.example.demo.dto.InterviewSessionDetailResponse;
import com.example.demo.dto.SubmitInterviewRequest;
import com.example.demo.dto.TravelPlanRequest;
import com.example.demo.exception.GlobalExceptionHandler;

class DemoApplicationTests {

	private ChatModel chatModel;
	private UserRepository userRepository;
	private InterviewSessionRepository sessionRepository;
	private BackendService backendService;
	private UserAccountService userAccountService;
	private InterviewCoachService interviewCoachService;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		chatModel = Mockito.mock(ChatModel.class);
		userRepository = Mockito.mock(UserRepository.class);
		sessionRepository = Mockito.mock(InterviewSessionRepository.class);
		backendService = new BackendService(chatModel);
		userAccountService = new UserAccountService(userRepository, new BCryptPasswordEncoder());
		interviewCoachService = new InterviewCoachService(chatModel, sessionRepository, userAccountService, backendService);
		AiController controller = new AiController(backendService);
		mockMvc = MockMvcBuilders.standaloneSetup(controller)
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	// =========================================================================
	// BackendService Tests
	// =========================================================================

	@Test
	void generateTravelPlanRendersMarkdownAndEscapesHtml() {
		Usage usage = mock(Usage.class);
		when(usage.getPromptTokens()).thenReturn(15);
		when(usage.getCompletionTokens()).thenReturn(25);
		when(usage.getTotalTokens()).thenReturn(40);
		ChatResponseMetadata metadata = ChatResponseMetadata.builder().usage(usage).build();

		ChatResponse mockResponse = new ChatResponse(
				List.of(new Generation(new AssistantMessage("## Day 1: Kyoto\n- Visit **Fushimi Inari** <script>alert(1)</script>"))),
				metadata);
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		TravelPlanRequest request = new TravelPlanRequest("Japan", "2 weeks", "History and food", "Moderate");
		AiResponse result = backendService.generateTravelPlan(request);

		assertThat(result.userPrompt()).contains("Japan", "2 weeks", "History and food", "Moderate");
		assertThat(result.markdown()).contains("## Day 1: Kyoto");
		assertThat(result.html()).contains("<h2>Day 1: Kyoto</h2>");
		assertThat(result.html()).contains("<strong>Fushimi Inari</strong>");
		assertThat(result.html()).doesNotContain("<script>");
	}

	@Test
	void generateTravelPlanAppliesDefaultFallbacksWhenFieldsAreBlank() {
		ChatResponse mockResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("Suggested plan"))));
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		TravelPlanRequest blankRequest = new TravelPlanRequest("   ", null, "", null);
		AiResponse result = backendService.generateTravelPlan(blankRequest);

		assertThat(result.userPrompt())
				.contains("Open to suggestions")
				.contains("Flexible")
				.contains("General sightseeing and local culture")
				.contains("Moderate / flexible");
	}

	@Test
	void multiTurnChatPreservesRoleBoundariesAndSkipsBlankMessages() {
		ChatResponse mockResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("Take the Shinkansen bullet train."))));
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		List<ChatMessage> history = new ArrayList<>();
		history.add(new ChatMessage(ChatMessage.Role.USER, "Plan a trip to Japan"));
		history.add(null);
		history.add(new ChatMessage(ChatMessage.Role.USER, "   "));
		history.add(new ChatMessage(ChatMessage.Role.ASSISTANT, "Here is your itinerary for Tokyo and Kyoto."));
		history.add(new ChatMessage(ChatMessage.Role.USER, "How should I travel between them?"));

		AiResponse response = backendService.chat(history);
		assertThat(response.markdown()).isEqualTo("Take the Shinkansen bullet train.");

		ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
		verify(chatModel).call(promptCaptor.capture());

		List<Message> sentMessages = promptCaptor.getValue().getInstructions();
		assertThat(sentMessages).hasSize(4);
		assertThat(sentMessages.get(0)).isInstanceOf(SystemMessage.class);
		assertThat(sentMessages.get(1)).isInstanceOf(UserMessage.class);
		assertThat(sentMessages.get(2)).isInstanceOf(AssistantMessage.class);
		assertThat(sentMessages.get(3)).isInstanceOf(UserMessage.class);
		assertThat(promptCaptor.getValue().getOptions().getModel()).isEqualTo("gemini-3.8-flash");
	}

	@Test
	void chatThrowsIllegalArgumentExceptionWhenHistoryIsNullOrEmpty() {
		assertThatThrownBy(() -> backendService.chat(null))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("Conversation history cannot be empty");

		assertThatThrownBy(() -> backendService.chat(List.of()))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("Conversation history cannot be empty");
	}

	@Test
	void getAiResponseAndNullModelResponsesAreHandledGracefully() {
		when(chatModel.call(any(Prompt.class))).thenReturn(null);
		assertThat(backendService.getAiResponse("Hello")).isEmpty();

		ChatResponse emptyResultResponse = mock(ChatResponse.class);
		when(emptyResultResponse.getResult()).thenReturn(null);
		when(chatModel.call(any(Prompt.class))).thenReturn(emptyResultResponse);
		assertThat(backendService.getAiResponse("Hello")).isEmpty();

		Generation nullOutputGen = mock(Generation.class);
		when(nullOutputGen.getOutput()).thenReturn(null);
		when(emptyResultResponse.getResult()).thenReturn(nullOutputGen);
		assertThat(backendService.getAiResponse("Hello")).isEmpty();

		AssistantMessage nullTextMessage = mock(AssistantMessage.class);
		when(nullTextMessage.getText()).thenReturn(null);
		when(nullOutputGen.getOutput()).thenReturn(nullTextMessage);
		assertThat(backendService.getAiResponse("Hello")).isEmpty();
	}

	@Test
	void customModelNameAndOptionsAreAppliedToPrompt() {
		BackendService customService = new BackendService(chatModel, "gemini-2.5-pro");
		ChatResponse mockResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("Custom model reply"))));
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		String html = customService.getAiResponse("Test custom model");
		assertThat(html).isEqualTo("<p>Custom model reply</p>\n");

		ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
		verify(chatModel).call(promptCaptor.capture());

		GoogleGenAiChatOptions options = (GoogleGenAiChatOptions) promptCaptor.getValue().getOptions();
		assertThat(options.getModel()).isEqualTo("gemini-2.5-pro");
		assertThat(options.getThinkingLevel()).isEqualTo(GoogleGenAiThinkingLevel.LOW);
		assertThat(options.getTemperature()).isEqualTo(0.2);
	}

	@Test
	void renderMarkdownToHtmlHandlesBlankAndValidMarkdown() {
		assertThat(backendService.renderMarkdownToHtml(null)).isEmpty();
		assertThat(backendService.renderMarkdownToHtml("   ")).isEmpty();
		assertThat(backendService.renderMarkdownToHtml("**Bold**")).isEqualTo("<p><strong>Bold</strong></p>\n");
	}

	// =========================================================================
	// AiController & GlobalExceptionHandler Tests
	// =========================================================================

	@Test
	void controllerPlanEndpointReturnsStructuredJson() throws Exception {
		ChatResponse mockResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("### Paris Plan"))));
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		mockMvc.perform(post("/ai/plan")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "destination": "Paris",
						  "dates": "5 days",
						  "interests": "Museums",
						  "budget": "Mid-range"
						}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.markdown").value("### Paris Plan"))
				.andExpect(jsonPath("$.html").value("<h3>Paris Plan</h3>\n"));
	}

	@Test
	void controllerChatEndpointReturnsStructuredJson() throws Exception {
		ChatResponse mockResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("Pack an umbrella!"))));
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		mockMvc.perform(post("/ai/chat")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "messages": [
						    { "role": "USER", "content": "What should I pack for London?" }
						  ]
						}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.userPrompt").value("What should I pack for London?"))
				.andExpect(jsonPath("$.markdown").value("Pack an umbrella!"))
				.andExpect(jsonPath("$.html").value("<p>Pack an umbrella!</p>\n"));
	}

	@Test
	void controllerGenerateLegacyEndpointReturnsRenderedHtml() throws Exception {
		ChatResponse mockResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("Rome Itinerary"))));
		when(chatModel.call(any(Prompt.class))).thenReturn(mockResponse);

		mockMvc.perform(post("/ai/generate")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						["Destination: Rome", "Duration: 3 days"]
						"""))
				.andExpect(status().isOk())
				.andExpect(content().string("<p>Rome Itinerary</p>\n"));
	}

	@Test
	void controllerGenerateLegacyEndpointRejectsEmptyListWithBadRequest() throws Exception {
		mockMvc.perform(post("/ai/generate")
				.contentType(MediaType.APPLICATION_JSON)
				.content("[]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.title").value("Bad Request"))
				.andExpect(jsonPath("$.detail").value("Chat request list cannot be empty."));
	}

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
	void controllerPlanValidationRejectsOversizedDestination() throws Exception {
		String oversizedDestination = "A".repeat(201);
		mockMvc.perform(post("/ai/plan")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "destination": "%s"
						}
						""".formatted(oversizedDestination)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.title").value("Invalid Request Parameters"))
				.andExpect(jsonPath("$.detail").value("destination: Destination must be 200 characters or fewer"));
	}

	@Test
	void controllerChatValidationRejectsBlankMessageContent() throws Exception {
		mockMvc.perform(post("/ai/chat")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "messages": [
						    { "role": "USER", "content": "   " }
						  ]
						}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.title").value("Invalid Request Parameters"));
	}

	@Test
	void controllerChatValidationRejectsEmptyMessages() throws Exception {
		mockMvc.perform(post("/ai/chat")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "messages": []
						}
						"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.title").value("Invalid Request Parameters"));
	}

	@Test
	void globalExceptionHandlerHandlesUnexpectedRuntimeExceptions() throws Exception {
		when(chatModel.call(any(Prompt.class))).thenThrow(new RuntimeException("Vertex AI quota exceeded"));

		mockMvc.perform(post("/ai/plan")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "destination": "Tokyo"
						}
						"""))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.title").value("AI Service Error"))
				.andExpect(jsonPath("$.detail").value("Failed to generate a response from the AI service. Please try again shortly."));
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
	void chatRequestDefensivelyCopiesMessagesList() {
		List<ChatMessage> mutableList = new ArrayList<>();
		mutableList.add(new ChatMessage(ChatMessage.Role.USER, "Hi"));

		ChatRequest chatRequest = new ChatRequest(mutableList);
		mutableList.clear();

		assertThat(chatRequest.messages()).hasSize(1);
		assertThat(new ChatRequest(null).messages()).isEqualTo(Collections.emptyList());
	}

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
