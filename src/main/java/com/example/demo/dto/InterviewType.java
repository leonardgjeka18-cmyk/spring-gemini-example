package com.example.demo.dto;

import java.util.Locale;

/**
 * Supported practice interview types.
 */
public enum InterviewType {
	GENERAL("General"),
	BEHAVIORAL("Behavioral"),
	TECHNICAL("Technical"),
	MIXED("Mixed");

	private final String displayName;

	InterviewType(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	public static InterviewType parseOrDefault(String rawType) {
		if (rawType == null || rawType.isBlank()) {
			return GENERAL;
		}
		String normalized = rawType.trim().toUpperCase(Locale.ROOT);
		for (InterviewType type : values()) {
			if (type.name().equals(normalized)) {
				return type;
			}
		}
		throw new IllegalArgumentException(
				"Invalid interview type '" + rawType + "'. Allowed values: general, behavioral, technical, mixed.");
	}
}
