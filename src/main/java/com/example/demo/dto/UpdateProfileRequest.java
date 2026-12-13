package com.example.demo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for saving or updating the authenticated user's profile.
 */
public record UpdateProfileRequest(
		@NotBlank(message = "First name is required")
		@Size(max = 100, message = "First name must be 100 characters or fewer")
		String firstName,
		@NotBlank(message = "Last name is required")
		@Size(max = 100, message = "Last name must be 100 characters or fewer")
		String lastName,
		@NotBlank(message = "Email is required")
		@Email(message = "Please provide a valid email address")
		@Size(max = 254, message = "Email must be 254 characters or fewer")
		String email) {
}
