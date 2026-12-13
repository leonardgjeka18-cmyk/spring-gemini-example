package com.example.demo;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Routes the root path to the AI Interview Coach application and redirects legacy user page paths.
 */
@Controller
public class PageController {

	@GetMapping("/")
	public String root() {
		return "forward:/interview.html";
	}

	@GetMapping("/user.html")
	public String legacyUserPage() {
		return "redirect:/profile.html";
	}
}
