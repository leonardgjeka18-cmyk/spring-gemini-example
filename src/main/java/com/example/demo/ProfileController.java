package com.example.demo;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.dto.ProfileResponse;
import com.example.demo.dto.UpdateProfileRequest;

import jakarta.validation.Valid;

/**
 * Authenticated self-service profile endpoints scoped strictly to the current logged-in user.
 */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

	private final UserAccountService userAccountService;

	public ProfileController(UserAccountService userAccountService) {
		this.userAccountService = userAccountService;
	}

	@GetMapping
	public ResponseEntity<ProfileResponse> getProfile(Authentication authentication) {
		return ResponseEntity.ok(userAccountService.getProfile(authentication));
	}

	@PutMapping
	public ResponseEntity<ProfileResponse> updateProfile(
			Authentication authentication,
			@Valid @RequestBody UpdateProfileRequest request) {
		return ResponseEntity.ok(userAccountService.updateProfile(authentication, request));
	}
}
