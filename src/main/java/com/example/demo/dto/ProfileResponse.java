package com.example.demo.dto;

import java.time.Instant;

/**
 * Safe profile representation returned for the currently authenticated user.
 */
public record ProfileResponse(
		String username,
		String firstName,
		String lastName,
		String email,
		Instant updatedAt) {
}
