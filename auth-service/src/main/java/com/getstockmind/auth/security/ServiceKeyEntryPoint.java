package com.getstockmind.auth.security;

import java.io.IOException;

import com.getstockmind.auth.web.Problems;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Answers a request that has no valid service key.
 * <p>
 * This is a 403, not a 401. From this service a 401 always means that the user's own
 * credentials or session were refused, and the frontend reacts to it by clearing their
 * cookies. A misconfigured key must not log everyone out.
 */
@Component
public class ServiceKeyEntryPoint implements AuthenticationEntryPoint {

	private static final Logger logger = LoggerFactory.getLogger(ServiceKeyEntryPoint.class);

	private final JsonMapper jsonMapper;

	public ServiceKeyEntryPoint(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
			throws IOException {
		// Keys that differ between the two apps fail every login, so say why. Never log
		// the key itself.
		logger.warn("Rejected {} request: {} service key", request.getMethod(),
				request.getHeader(ServiceKeyFilter.HEADER) == null ? "missing" : "wrong");
		ProblemDetail problem = Problems.of(HttpStatus.FORBIDDEN, "invalid_service_key",
				"Missing or invalid service key");
		response.setStatus(problem.getStatus());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		this.jsonMapper.writeValue(response.getOutputStream(), problem);
	}

}
