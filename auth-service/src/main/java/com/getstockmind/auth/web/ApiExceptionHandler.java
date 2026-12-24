package com.getstockmind.auth.web;

import java.util.Locale;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns every exception into problem+json with a {@code code}. The parent class handles
 * Spring's own exceptions (bad JSON, unknown path, wrong method); this adds the code.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	/**
	 * Without this, a database failure during login would reach Spring Security as an
	 * AuthenticationException and be answered with "invalid service key".
	 */
	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception ex) {
		log.error("Unhandled exception", ex);
		return Problems.of(HttpStatus.INTERNAL_SERVER_ERROR, "internal_error", "Internal server error");
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		// Only the messages: the errors also carry the rejected values, passwords included.
		String detail = ex.getAllErrors()
			.stream()
			.map(DefaultMessageSourceResolvable::getDefaultMessage)
			.sorted()
			.collect(Collectors.joining(". ", "", "."));
		ProblemDetail problem = Problems.of(HttpStatus.BAD_REQUEST, "invalid_request", "Invalid request");
		problem.setDetail(detail);
		return handleExceptionInternal(ex, problem, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers, HttpStatusCode status,
			WebRequest request) {
		if (body instanceof ProblemDetail problem
				&& (problem.getProperties() == null || !problem.getProperties().containsKey("code"))) {
			ProblemDetail coded = Problems.of(HttpStatus.valueOf(status.value()), codeFor(status), problem.getTitle());
			coded.setDetail(problem.getDetail());
			return super.createResponseEntity(coded, headers, status, request);
		}
		return super.createResponseEntity(body, headers, status, request);
	}

	private static String codeFor(HttpStatusCode status) {
		return switch (status.value()) {
			case 400 -> "invalid_request";
			case 500 -> "internal_error";
			default -> HttpStatus.valueOf(status.value()).name().toLowerCase(Locale.ROOT);
		};
	}

}
