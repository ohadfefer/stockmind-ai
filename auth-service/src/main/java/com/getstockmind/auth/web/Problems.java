package com.getstockmind.auth.web;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * RFC 9457 problem+json in the same shape as the frontend's {@code lib/http/problem.ts}:
 * clients switch on {@code code}, and {@code type} is derived from it.
 */
public final class Problems {

	private static final String BASE = "https://getstockmind.com/problems/";

	private Problems() {
	}

	public static ProblemDetail of(HttpStatus status, String code, String title) {
		ProblemDetail problem = ProblemDetail.forStatus(status);
		problem.setType(URI.create(BASE + code));
		problem.setTitle(title);
		problem.setProperty("code", code);
		return problem;
	}

	/** The same problem as an exception, for code below the controllers. */
	public static ErrorResponseException exception(HttpStatus status, String code, String title) {
		return new ErrorResponseException(status, of(status, code, title), null);
	}

}
