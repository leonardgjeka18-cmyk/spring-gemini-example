package com.example.demo.dto;

/**
 * Minimal authenticated user info displayed in navigation headers.
 */
public record AuthUserResponse(
		String username,
		String firstName,
		String lastName) {
}
