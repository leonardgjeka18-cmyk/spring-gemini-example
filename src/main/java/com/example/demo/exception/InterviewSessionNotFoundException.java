package com.example.demo.exception;

/**
 * Thrown when a requested interview session record does not exist.
 */
public class InterviewSessionNotFoundException extends RuntimeException {

	public InterviewSessionNotFoundException(Long id) {
		super("Interview session not found with id: " + id);
	}
}
