package com.example.demo;

import java.time.Instant;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.example.demo.dto.AuthUserResponse;
import com.example.demo.dto.ProfileResponse;
import com.example.demo.dto.RegisterRequest;
import com.example.demo.dto.UpdateProfileRequest;
import com.example.demo.exception.DuplicateUsernameException;

/**
 * Handles user registration, password hashing, and authenticated self-service profile management.
 */
@Service
public class UserAccountService {

	private static final Logger logger = LoggerFactory.getLogger(UserAccountService.class);

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;

	public UserAccountService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
	}

	public static String normalizeUsername(String username) {
		if (!StringUtils.hasText(username)) {
			throw new IllegalArgumentException("Username is required.");
		}
		return username.trim().toLowerCase(Locale.ROOT);
	}

	public AuthUserResponse register(RegisterRequest request) {
		String normalizedUsername = normalizeUsername(request.username());
		if (userRepository.existsByUsername(normalizedUsername)) {
			throw new DuplicateUsernameException(normalizedUsername);
		}

		Instant now = Instant.now();
		User user = new User();
		user.setUsername(normalizedUsername);
		user.setPasswordHash(passwordEncoder.encode(request.password()));
		user.setFirstName(request.firstName().trim());
		user.setLastName(request.lastName().trim());
		user.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
		user.setCreatedAt(now);
		user.setUpdatedAt(now);

		User saved = userRepository.save(user);
		logger.info("Registered new user account '{}'", saved.getUsername());
		return new AuthUserResponse(saved.getUsername(), saved.getFirstName(), saved.getLastName());
	}

	public User getRequiredCurrentUser(Authentication authentication) {
		if (authentication == null || !authentication.isAuthenticated()
				|| !StringUtils.hasText(authentication.getName())
				|| "anonymousUser".equals(authentication.getName())) {
			throw new AccessDeniedException("Authentication is required.");
		}
		String normalizedUsername = normalizeUsername(authentication.getName());
		return userRepository.findByUsername(normalizedUsername)
				.orElseThrow(() -> new AccessDeniedException("Authenticated user account was not found."));
	}

	public AuthUserResponse getAuthUser(Authentication authentication) {
		User user = getRequiredCurrentUser(authentication);
		return new AuthUserResponse(
				user.getUsername(),
				nullToEmpty(user.getFirstName()),
				nullToEmpty(user.getLastName()));
	}

	public ProfileResponse getProfile(Authentication authentication) {
		User user = getRequiredCurrentUser(authentication);
		return toProfileResponse(user);
	}

	public ProfileResponse updateProfile(Authentication authentication, UpdateProfileRequest request) {
		User user = getRequiredCurrentUser(authentication);
		user.setFirstName(request.firstName().trim());
		user.setLastName(request.lastName().trim());
		user.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
		user.setUpdatedAt(Instant.now());

		User saved = userRepository.save(user);
		logger.info("Updated profile for user '{}'", saved.getUsername());
		return toProfileResponse(saved);
	}

	private static ProfileResponse toProfileResponse(User user) {
		return new ProfileResponse(
				user.getUsername(),
				nullToEmpty(user.getFirstName()),
				nullToEmpty(user.getLastName()),
				nullToEmpty(user.getEmail()),
				user.getUpdatedAt());
	}

	private static String nullToEmpty(String value) {
		return value != null ? value : "";
	}
}
