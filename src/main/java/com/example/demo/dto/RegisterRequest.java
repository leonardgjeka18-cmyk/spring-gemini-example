package com.example.demo.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request payload for registering a new user account.
 */
public record RegisterRequest(
		@NotBlank(message = "Username is required")
		@Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
		@Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "Username may only contain letters, numbers, dots, underscores, and hyphens")
		String username,
		@NotBlank(message = "Password is required")
		@Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
		String password,
                @NotBlank(message = "First name is required")
                @Size(max = 100, message = "First name must be 100 characters or fewer") String firstName,
                @NotBlank(message = "Last name is required")
                @Size(max = 100, message = "Last name must be 100 characters or fewer") String lastName,
                @NotBlank(message = "Email is required")
                @Email(message = "Please provide a valid email address")
                @Size(max = 254, message = "Email must be 254 characters or fewer") String email) {

	public RegisterRequest {
		username = username != null ? username.trim() : null;
	}
}
