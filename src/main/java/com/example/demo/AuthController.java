package com.example.demo;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.dto.AuthUserResponse;
import com.example.demo.dto.RegisterRequest;

import jakarta.validation.Valid;

/**
 * Endpoints for registration, CSRF token inspection, and current authenticated user identity.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final UserAccountService userAccountService;

	public AuthController(UserAccountService userAccountService) {
		this.userAccountService = userAccountService;
	}

	@GetMapping("/csrf")
	public Map<String, String> csrf(CsrfToken csrfToken) {
		if (csrfToken == null) {
			return Map.of();
		}
		return Map.of(
				"token", csrfToken.getToken(),
				"headerName", csrfToken.getHeaderName(),
				"parameterName", csrfToken.getParameterName());
	}

	@PostMapping("/register")
	public ResponseEntity<AuthUserResponse> register(@Valid @RequestBody RegisterRequest request) {
		AuthUserResponse created = userAccountService.register(request);
		return ResponseEntity.status(HttpStatus.CREATED).body(created);
	}

	@GetMapping("/me")
	public ResponseEntity<AuthUserResponse> currentUser(Authentication authentication) {
		return ResponseEntity.ok(userAccountService.getAuthUser(authentication));
	}
}
