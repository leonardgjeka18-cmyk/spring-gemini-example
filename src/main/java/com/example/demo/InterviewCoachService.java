package com.example.demo;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.google.genai.common.GoogleGenAiThinkingLevel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.example.demo.dto.GenerateQuestionsRequest;
import com.example.demo.dto.GenerateQuestionsResponse;
import com.example.demo.dto.InterviewSessionDetailResponse;
import com.example.demo.dto.InterviewSessionSummaryResponse;
import com.example.demo.dto.InterviewType;
import com.example.demo.dto.SubmitInterviewRequest;
import com.example.demo.exception.InterviewSessionNotFoundException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Coordinates Vertex AI Gemini interview coaching prompts and Cloud Datastore persistence
 * for authenticated practice interview sessions.
 */
@Service
public class InterviewCoachService implements InterviewService {

	private static final Logger logger = LoggerFactory.getLogger(InterviewCoachService.class);
	private static final int QUESTION_COUNT = 5;
	private static final int DEFAULT_PRACTICE_SCORE = 70;
	private static final Pattern NUMBERED_LINE_PATTERN = Pattern.compile("^\\s*(?:Q\\d+|\\d+)[.):\\-]+\\s*(.+)$");
	private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder().build();

	private static final String QUESTION_SYSTEM_PROMPT = """
			You are an experienced AI Interview Coach helping candidates practice for job interviews.
			Generate exactly 5 thoughtful, realistic interview questions tailored to the user's job title and interview type.
			Return ONLY valid JSON with no markdown code fences and no extra text, using this exact schema:
			{"questions": ["Question 1", "Question 2", "Question 3", "Question 4", "Question 5"]}
			""";

	private static final String EVALUATION_SYSTEM_PROMPT = """
			You are an encouraging, constructive AI Interview Coach evaluating a practice interview.
			This score and feedback are for practice only.
			Evaluate the candidate's 5 answers for clarity, relevance, structure (such as STAR for behavioral questions), and technical/role depth.
			Return ONLY valid JSON with no markdown code fences and no extra text, using this exact schema:
			{
			  "overallScore": 82,
			  "overallFeedback": "Concise markdown summary with Strengths, Areas to Improve, and Next Steps.",
			  "questionFeedback": [
			    "Specific coaching feedback for question 1.",
			    "Specific coaching feedback for question 2.",
			    "Specific coaching feedback for question 3.",
			    "Specific coaching feedback for question 4.",
			    "Specific coaching feedback for question 5."
			  ]
			}
			""";

	private final ChatModel chatModel;
	private final InterviewSessionRepository sessionRepository;
	private final UserAccountService userAccountService;
	private final BackendService backendService;
	private final String modelName;

	public InterviewCoachService(
			ChatModel chatModel,
			InterviewSessionRepository sessionRepository,
			UserAccountService userAccountService,
			BackendService backendService) {
		this(chatModel, sessionRepository, userAccountService, backendService, "gemini-3.8-flash");
	}

	@Autowired
	public InterviewCoachService(
			ChatModel chatModel,
			InterviewSessionRepository sessionRepository,
			UserAccountService userAccountService,
			BackendService backendService,
			@Value("${spring.ai.google.genai.chat.options.model:gemini-3.8-flash}") String modelName) {
		this.chatModel = chatModel;
		this.sessionRepository = sessionRepository;
		this.userAccountService = userAccountService;
		this.backendService = backendService;
		this.modelName = modelName;
	}

	@Retryable(includes = { RuntimeException.class }, maxRetries = 3, delay = 2000, multiplier = 2)
	public GenerateQuestionsResponse generateQuestions(GenerateQuestionsRequest request) {
		String jobTitle = normalizeJobTitle(request.jobTitle());
		InterviewType interviewType = InterviewType.parseOrDefault(request.interviewType());

		String userPrompt = "Job Title: " + jobTitle + "\n"
				+ "Interview Type: " + interviewType.displayName() + "\n"
				+ "Generate exactly 5 interview questions appropriate for this role and interview focus.";

		String rawResponse = callGemini(QUESTION_SYSTEM_PROMPT, userPrompt);
		if (!StringUtils.hasText(rawResponse)) {
			throw new IllegalStateException("AI service returned an empty response while generating interview questions.");
		}

		List<String> questions = parseQuestions(rawResponse, jobTitle, interviewType);
		logger.info("Generated {} {} interview questions for role '{}'", questions.size(), interviewType, jobTitle);
		return new GenerateQuestionsResponse(jobTitle, interviewType.name(), questions);
	}

	@Retryable(includes = { RuntimeException.class }, maxRetries = 3, delay = 2000, multiplier = 2)
	public InterviewSessionDetailResponse submitAndEvaluate(
			Authentication authentication,
			SubmitInterviewRequest request) {
		User currentUser = userAccountService.getRequiredCurrentUser(authentication);
		String jobTitle = normalizeJobTitle(request.jobTitle());
		InterviewType interviewType = InterviewType.parseOrDefault(request.interviewType());

		List<String> questions = normalizeFiveItems(request.questions(), "question");
		List<String> answers = normalizeFiveItems(request.answers(), "answer");

		String evaluationPrompt = buildEvaluationPrompt(jobTitle, interviewType, questions, answers);
		String rawResponse = callGemini(EVALUATION_SYSTEM_PROMPT, evaluationPrompt);
		if (!StringUtils.hasText(rawResponse)) {
			throw new IllegalStateException("AI service returned an empty response while evaluating answers.");
		}

		EvaluationResult evaluation = parseEvaluation(rawResponse);

		InterviewSession session = new InterviewSession();
		session.setUserId(currentUser.getId());
		session.setJobTitle(jobTitle);
		session.setInterviewType(interviewType.name());
		session.setOverallScore(evaluation.overallScore());
		session.setOverallFeedback(evaluation.overallFeedback());
		session.setQuestions(questions);
		session.setAnswers(answers);
		session.setQuestionFeedback(evaluation.questionFeedback());
		session.setCreatedAt(Instant.now());

		InterviewSession saved = sessionRepository.save(session);
		logger.info("Saved practice interview session {} for user '{}'", saved.getId(), currentUser.getUsername());
		return toDetailResponse(saved);
	}

	public List<InterviewSessionSummaryResponse> listOwnSessions(Authentication authentication) {
		User currentUser = userAccountService.getRequiredCurrentUser(authentication);
		List<InterviewSession> sessions = sessionRepository.findByUserId(currentUser.getId());
		if (sessions == null || sessions.isEmpty()) {
			return List.of();
		}
		return sessions.stream()
				.sorted(Comparator.comparing(
						InterviewSession::getCreatedAt,
						Comparator.nullsLast(Comparator.reverseOrder())))
				.map(InterviewCoachService::toSummaryResponse)
				.toList();
	}

	public InterviewSessionDetailResponse getOwnSessionDetail(Authentication authentication, Long sessionId) {
		InterviewSession session = getOwnedSessionOrThrow(authentication, sessionId);
		return toDetailResponse(session);
	}

	public void deleteOwnSession(Authentication authentication, Long sessionId) {
		InterviewSession session = getOwnedSessionOrThrow(authentication, sessionId);
		sessionRepository.deleteById(session.getId());
		logger.info("Deleted practice interview session {}", session.getId());
	}

	private InterviewSession getOwnedSessionOrThrow(Authentication authentication, Long sessionId) {
		if (sessionId == null) {
			throw new IllegalArgumentException("Session id must not be null.");
		}
		User currentUser = userAccountService.getRequiredCurrentUser(authentication);
		InterviewSession session = sessionRepository.findById(sessionId)
				.orElseThrow(() -> new InterviewSessionNotFoundException(sessionId));

		if (currentUser.getId() == null || !currentUser.getId().equals(session.getUserId())) {
			throw new AccessDeniedException("You do not have access to this interview session.");
		}
		return session;
	}

	private String callGemini(String systemPrompt, String userPrompt) {
		List<Message> messages = List.of(
				new SystemMessage(systemPrompt),
				new UserMessage(userPrompt));

		GoogleGenAiChatOptions options = GoogleGenAiChatOptions.builder()
				.model(this.modelName)
				.thinkingLevel(GoogleGenAiThinkingLevel.LOW)
				.temperature(0.2)
				.build();

		ChatResponse response = this.chatModel.call(new Prompt(messages, options));
		if (response == null) {
			return "";
		}
		Generation result = response.getResult();
		if (result == null) {
			return "";
		}
		AssistantMessage output = result.getOutput();
		if (output == null) {
			return "";
		}
		String text = output.getText();
		return text != null ? text.trim() : "";
	}

	List<String> parseQuestions(String rawResponse, String jobTitle, InterviewType interviewType) {
		String cleaned = stripCodeFences(rawResponse);
		List<String> parsed = new ArrayList<>();

		try {
			JsonNode root = OBJECT_MAPPER.readTree(cleaned);
			JsonNode arrayNode = root.isArray() ? root : root.path("questions");
			if (arrayNode.isArray()) {
				for (JsonNode item : arrayNode) {
					String q = item.asString("").trim();
					if (StringUtils.hasText(q)) {
						parsed.add(q);
					}
				}
			}
		} catch (Exception ex) {
			logger.debug("Questions response was not strict JSON; falling back to line parsing: {}", ex.getMessage());
		}

		if (parsed.isEmpty()) {
			for (String line : cleaned.split("\\R")) {
				String trimmed = line.trim();
				if (!StringUtils.hasText(trimmed)) {
					continue;
				}
				Matcher matcher = NUMBERED_LINE_PATTERN.matcher(trimmed);
				String candidate = matcher.matches() ? matcher.group(1).trim() : trimmed;
				if (candidate.startsWith("- ") || candidate.startsWith("* ")) {
					candidate = candidate.substring(2).trim();
				}
				if (StringUtils.hasText(candidate)) {
					parsed.add(candidate);
				}
			}
		}

		if (parsed.isEmpty()) {
			throw new IllegalStateException("Could not parse interview questions from AI response.");
		}

		if (parsed.size() > QUESTION_COUNT) {
			return List.copyOf(parsed.subList(0, QUESTION_COUNT));
		}

		List<String> fallbackPool = fallbackQuestionsFor(jobTitle, interviewType);
		int fallbackIdx = 0;
		while (parsed.size() < QUESTION_COUNT && fallbackIdx < fallbackPool.size()) {
			parsed.add(fallbackPool.get(fallbackIdx++));
		}
		return List.copyOf(parsed);
	}

	EvaluationResult parseEvaluation(String rawResponse) {
		String cleaned = stripCodeFences(rawResponse);
		try {
			JsonNode root = OBJECT_MAPPER.readTree(cleaned);
			if (root.isObject()) {
				int score = clampScore(root.path("overallScore").asInt(DEFAULT_PRACTICE_SCORE));
				String overallFeedback = root.path("overallFeedback").asString("").trim();
				if (!StringUtils.hasText(overallFeedback)) {
					overallFeedback = "Thank you for completing this practice session. Review the question-by-question notes below for ways to sharpen your examples.";
				}

				List<String> perQuestion = new ArrayList<>();
				JsonNode feedbackArray = root.path("questionFeedback");
				if (feedbackArray.isArray()) {
					for (JsonNode item : feedbackArray) {
						String note = item.asString("").trim();
						if (StringUtils.hasText(note)) {
							perQuestion.add(note);
						}
					}
				}
				List<String> alignedFeedback = alignToFiveFeedbackItems(perQuestion);
				return new EvaluationResult(score, overallFeedback, alignedFeedback);
			}
		} catch (Exception ex) {
			logger.debug("Evaluation response was not strict JSON; using text fallback: {}", ex.getMessage());
		}

		return new EvaluationResult(
				DEFAULT_PRACTICE_SCORE,
				cleaned,
				alignToFiveFeedbackItems(List.of()));
	}

	private static List<String> alignToFiveFeedbackItems(List<String> rawFeedback) {
		List<String> result = new ArrayList<>(QUESTION_COUNT);
		for (int i = 0; i < QUESTION_COUNT; i++) {
			if (i < rawFeedback.size() && StringUtils.hasText(rawFeedback.get(i))) {
				result.add(rawFeedback.get(i));
			} else {
				result.add("Consider strengthening this answer with a specific example, clear reasoning, and measurable outcomes.");
			}
		}
		return List.copyOf(result);
	}

	private static List<String> fallbackQuestionsFor(String jobTitle, InterviewType type) {
		return List.of(
				"Walk me through a recent project or accomplishment that best prepares you for a " + jobTitle + " role.",
				"Describe a challenging problem you encountered while working toward a goal and how you resolved it.",
				"How do you prioritize competing deadlines or requirements in a "
						+ type.displayName().toLowerCase(Locale.ROOT) + " context?",
				"Tell me about a time you received constructive feedback and how you applied it.",
				"What would your main focus be in your first 90 days as a " + jobTitle + "?");
	}

	private static String buildEvaluationPrompt(
			String jobTitle,
			InterviewType interviewType,
			List<String> questions,
			List<String> answers) {
		StringBuilder sb = new StringBuilder();
		sb.append("Job Title: ").append(jobTitle).append('\n');
		sb.append("Interview Type: ").append(interviewType.displayName()).append("\n\n");
		for (int i = 0; i < QUESTION_COUNT; i++) {
			sb.append("Question ").append(i + 1).append(": ").append(questions.get(i)).append('\n');
			sb.append("Candidate Answer ").append(i + 1).append(": ").append(answers.get(i)).append("\n\n");
		}
		return sb.toString();
	}

	private static List<String> normalizeFiveItems(List<String> items, String itemLabel) {
		if (items == null || items.size() != QUESTION_COUNT) {
			throw new IllegalArgumentException("Exactly " + QUESTION_COUNT + " " + itemLabel + "s are required.");
		}
		List<String> normalized = new ArrayList<>(QUESTION_COUNT);
		for (int i = 0; i < QUESTION_COUNT; i++) {
			String value = items.get(i);
			if (!StringUtils.hasText(value)) {
				throw new IllegalArgumentException("All 5 " + itemLabel + "s must be non-blank.");
			}
			normalized.add(value.trim());
		}
		return List.copyOf(normalized);
	}

	private static String normalizeJobTitle(String jobTitle) {
		if (!StringUtils.hasText(jobTitle)) {
			throw new IllegalArgumentException("Job title is required.");
		}
		return jobTitle.trim();
	}

	private static int clampScore(int score) {
		if (score < 0) {
			return 0;
		}
		return Math.min(score, 100);
	}

	static String stripCodeFences(String text) {
		String trimmed = text.trim();
		if (trimmed.startsWith("```")) {
			int firstNewline = trimmed.indexOf('\n');
			if (firstNewline != -1) {
				trimmed = trimmed.substring(firstNewline + 1);
			}
			if (trimmed.endsWith("```")) {
				trimmed = trimmed.substring(0, trimmed.length() - 3);
			}
		}
		return trimmed.trim();
	}

	private static InterviewSessionSummaryResponse toSummaryResponse(InterviewSession session) {
		return new InterviewSessionSummaryResponse(
				session.getId() != null ? session.getId().toString() : null,
				session.getJobTitle(),
				session.getInterviewType(),
				session.getOverallScore(),
				session.getCreatedAt());
	}

	private InterviewSessionDetailResponse toDetailResponse(InterviewSession session) {
		return new InterviewSessionDetailResponse(
				session.getId() != null ? session.getId().toString() : null,
				session.getJobTitle(),
				session.getInterviewType(),
				session.getOverallScore(),
				session.getOverallFeedback(),
				backendService.renderMarkdownToHtml(session.getOverallFeedback()),
				session.getQuestions(),
				session.getAnswers(),
				session.getQuestionFeedback(),
				session.getCreatedAt());
	}

	record EvaluationResult(int overallScore, String overallFeedback, List<String> questionFeedback) {
	}
}
