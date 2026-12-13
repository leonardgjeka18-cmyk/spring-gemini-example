package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.demo.exception.GlobalExceptionHandler;
import com.example.demo.security.DatastoreUserDetailsService;
import com.example.demo.security.SecurityConfig;

@WebMvcTest(controllers = {
		AuthController.class,
		ProfileController.class,
		InterviewController.class,

		PageController.class
})
@Import({
		SecurityConfig.class,
		DatastoreUserDetailsService.class,
		UserAccountService.class,
		InterviewCoachService.class,
		BackendService.class,
		GlobalExceptionHandler.class
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SecurityAndInterviewWebTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@MockitoBean
	private UserRepository userRepository;

	@MockitoBean
	private InterviewSessionRepository sessionRepository;

	@MockitoBean
	private ChatModel chatModel;

	@Test
	void unauthenticatedHtmlRequestsRedirectToLogin() throws Exception {
		mockMvc.perform(get("/"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login.html"));

		mockMvc.perform(get("/interview.html"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login.html"));

		mockMvc.perform(get("/profile.html"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login.html"));


		mockMvc.perform(get("/user.html"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login.html"));
	}

	@Test
	void unauthenticatedApiRequestsReturn401() throws Exception {
		mockMvc.perform(get("/api/profile"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/interviews/sessions"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/interviews/questions")
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "jobTitle": "Software Engineer" }
						"""))
				.andExpect(status().isUnauthorized());

	}

	@Test
	@Order(1)
	void publicPagesAndCsrfEndpointAreAccessibleWithoutAuth() throws Exception {
		mockMvc.perform(get("/login.html"))
				.andExpect(status().isOk())
				.andExpect(cookie().exists("XSRF-TOKEN"));

		mockMvc.perform(get("/register.html"))
				.andExpect(status().isOk())
				.andExpect(cookie().exists("XSRF-TOKEN"));

		mockMvc.perform(get("/api/auth/csrf"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").isNotEmpty());
	}

	@Test
	void registerRequiresCsrfHashesPasswordWithBcryptAndRejectsDuplicates() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "username": "sample_candidate", "password": "TestPassword123!", "firstName": "Sample", "lastName": "Candidate", "email": "sample@example.com" }
						"""))
				.andExpect(status().isForbidden());

		when(userRepository.existsByUsername("sample_candidate")).thenReturn(false);
		when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
			User u = invocation.getArgument(0);
			u.setId(101L);
			return u;
		});

		mockMvc.perform(post("/api/auth/register")
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "username": "  Sample_Candidate ", "password": "TestPassword123!", "firstName": "Sample", "lastName": "Candidate", "email": "sample@example.com" }
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.username").value("sample_candidate"));

		ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
		verify(userRepository).save(userCaptor.capture());
		assertThat(userCaptor.getValue().getFirstName()).isEqualTo("Sample");
                assertThat(userCaptor.getValue().getLastName()).isEqualTo("Candidate");
                assertThat(userCaptor.getValue().getEmail()).isEqualTo("sample@example.com");
                String storedHash = userCaptor.getValue().getPasswordHash();
		assertThat(storedHash).isNotBlank();
		assertThat(storedHash).isNotEqualTo("TestPassword123!");
		assertThat(passwordEncoder.matches("TestPassword123!", storedHash)).isTrue();

		when(userRepository.existsByUsername("sample_candidate")).thenReturn(true);
		mockMvc.perform(post("/api/auth/register")
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "username": "sample_candidate", "password": "TestPassword123!", "firstName": "Sample", "lastName": "Candidate", "email": "sample@example.com" }
						"""))
				.andExpect(status().isConflict());
	}

	@Test
	void formLoginAuthenticatesAgainstBcryptHashAndLogoutInvalidatesSession() throws Exception {
		User storedUser = new User();
		storedUser.setId(101L);
		storedUser.setUsername("sample_candidate");
		storedUser.setPasswordHash(passwordEncoder.encode("TestPassword123!"));
		when(userRepository.findByUsername("sample_candidate")).thenReturn(Optional.of(storedUser));

		mockMvc.perform(formLogin("/login").user("sample_candidate").password("TestPassword123!"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/interview.html"));

		mockMvc.perform(formLogin("/login").user("sample_candidate").password("WrongPassword!"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login.html?error=true"));

		mockMvc.perform(logout("/logout"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login.html?logout=true"));
	}

	@Test
	void authenticatedRootForwardsToInterviewAndLegacyUserListIsNotExposed() throws Exception {
		mockMvc.perform(get("/").with(user("sample_candidate")))
				.andExpect(status().isOk())
				.andExpect(forwardedUrl("/interview.html"));

		mockMvc.perform(get("/user.html").with(user("sample_candidate")))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/profile.html"));

		mockMvc.perform(get("/ai/user").with(user("sample_candidate")))
				.andExpect(status().isNotFound());
	}

	@Test
	void profileEndpointsReadAndEditOnlyCurrentAuthenticatedUser() throws Exception {
		User currentUser = new User();
		currentUser.setId(101L);
		currentUser.setUsername("sample_candidate");
		currentUser.setFirstName("Sample");
		currentUser.setLastName("Candidate");
		currentUser.setEmail("sample@example.test");
		when(userRepository.findByUsername("sample_candidate")).thenReturn(Optional.of(currentUser));
		when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

		mockMvc.perform(get("/api/profile").with(user("sample_candidate")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.username").value("sample_candidate"))
				.andExpect(jsonPath("$.firstName").value("Sample"))
				.andExpect(jsonPath("$.lastName").value("Candidate"))
				.andExpect(jsonPath("$.email").value("sample@example.test"))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		mockMvc.perform(put("/api/profile")
				.with(user("sample_candidate"))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "firstName": "Updated",
						  "lastName": "Tester",
						  "email": "updated@example.test"
						}
						"""))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/profile")
				.with(user("sample_candidate"))
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "firstName": "Updated",
						  "lastName": "Tester",
						  "email": "updated@example.test"
						}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.firstName").value("Updated"))
				.andExpect(jsonPath("$.lastName").value("Tester"))
				.andExpect(jsonPath("$.email").value("updated@example.test"));

		verify(userRepository, never()).findAll();
	}

	@Test
	void interviewPersistenceAndOwnershipIsolationAreEnforced() throws Exception {
		User owner = new User();
		owner.setId(101L);
		owner.setUsername("sample_candidate");
		when(userRepository.findByUsername("sample_candidate")).thenReturn(Optional.of(owner));

		User other = new User();
		other.setId(202L);
		other.setUsername("other_candidate");
		when(userRepository.findByUsername("other_candidate")).thenReturn(Optional.of(other));

		when(chatModel.call(any(Prompt.class)))
				.thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("""
						{"questions":["Q1","Q2","Q3","Q4","Q5"]}
						""")))))
				.thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("""
						{
						  "overallScore": 84,
						  "overallFeedback": "Strong practice run.",
						  "questionFeedback": ["F1","F2","F3","F4","F5"]
						}
						""")))));

		mockMvc.perform(post("/api/interviews/questions")
				.with(user("sample_candidate"))
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{ "jobTitle": "Cloud Engineer", "interviewType": "behavioral" }
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.interviewType").value("BEHAVIORAL"))
				.andExpect(jsonPath("$.questions.length()").value(5));

		when(sessionRepository.save(any(InterviewSession.class))).thenAnswer(invocation -> {
			InterviewSession s = invocation.getArgument(0);
			s.setId(777L);
			return s;
		});

		mockMvc.perform(post("/api/interviews/sessions")
				.with(user("sample_candidate"))
				.with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "jobTitle": "Cloud Engineer",
						  "interviewType": "BEHAVIORAL",
						  "questions": ["Q1","Q2","Q3","Q4","Q5"],
						  "answers": ["A1","A2","A3","A4","A5"]
						}
						"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value("777"))
				.andExpect(jsonPath("$.overallScore").value(84))
				.andExpect(jsonPath("$.questions.length()").value(5))
				.andExpect(jsonPath("$.answers.length()").value(5))
				.andExpect(jsonPath("$.questionFeedback.length()").value(5));

		InterviewSession saved = new InterviewSession();
		saved.setId(777L);
		saved.setUserId(101L);
		saved.setJobTitle("Cloud Engineer");
		saved.setInterviewType("BEHAVIORAL");
		saved.setOverallScore(84);
		saved.setOverallFeedback("Strong practice run.");
		saved.setQuestions(List.of("Q1", "Q2", "Q3", "Q4", "Q5"));
		saved.setAnswers(List.of("A1", "A2", "A3", "A4", "A5"));
		saved.setQuestionFeedback(List.of("F1", "F2", "F3", "F4", "F5"));
		saved.setCreatedAt(Instant.now());

		when(sessionRepository.findByUserId(101L)).thenReturn(List.of(saved));
		when(sessionRepository.findById(777L)).thenReturn(Optional.of(saved));

		mockMvc.perform(get("/api/interviews/sessions").with(user("sample_candidate")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value("777"))
				.andExpect(jsonPath("$[0].jobTitle").value("Cloud Engineer"));

		mockMvc.perform(get("/api/interviews/sessions/777").with(user("sample_candidate")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value("777"))
				.andExpect(jsonPath("$.overallFeedback").value("Strong practice run."));

		mockMvc.perform(get("/api/interviews/sessions/777").with(user("other_candidate")))
				.andExpect(status().isForbidden());

		mockMvc.perform(delete("/api/interviews/sessions/777")
				.with(user("other_candidate"))
				.with(csrf()))
				.andExpect(status().isForbidden());

		verify(sessionRepository, never()).deleteById(777L);
	}
}
