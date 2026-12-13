package com.example.demo.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.example.demo.User;
import com.example.demo.UserAccountService;
import com.example.demo.UserRepository;

/**
 * Loads user credentials from Google Cloud Datastore for Spring Security authentication.
 */
@Service
public class DatastoreUserDetailsService implements UserDetailsService {

	private final UserRepository userRepository;

	public DatastoreUserDetailsService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
		String normalizedUsername;
		try {
			normalizedUsername = UserAccountService.normalizeUsername(username);
		} catch (IllegalArgumentException ex) {
			throw new UsernameNotFoundException("Username is required.", ex);
		}

		User user = userRepository.findByUsername(normalizedUsername)
				.orElseThrow(() -> new UsernameNotFoundException("Invalid username or password."));

		if (user.getPasswordHash() == null || user.getPasswordHash().isBlank()) {
			throw new UsernameNotFoundException("Account credentials are not configured.");
		}

		return org.springframework.security.core.userdetails.User.withUsername(user.getUsername())
				.password(user.getPasswordHash())
				.roles("USER")
				.build();
	}
}
