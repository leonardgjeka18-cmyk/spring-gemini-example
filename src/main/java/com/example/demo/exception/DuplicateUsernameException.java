package com.example.demo.exception;

/**
 * Thrown when attempting to register with a username that already exists.
 */
public class DuplicateUsernameException extends RuntimeException {

	public DuplicateUsernameException(String username) {
		super("Username '" + username + "' is already taken.");
	}
}
