package com.getstockmind.auth.session;

import com.getstockmind.auth.web.ClientIp;
import com.getstockmind.auth.web.Problems;
import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Refresh and logout take the session token as {@code Authorization: Bearer <token>}. */
@RestController
@RequestMapping("/v1/sessions")
public class SessionController {

	private static final String BEARER = "Bearer ";

	private final SessionService sessions;

	public SessionController(SessionService sessions) {
		this.sessions = sessions;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	SessionTokens logIn(@Valid @RequestBody LoginRequest request, @RequestHeader(ClientIp.HEADER) String clientIp) {
		return this.sessions.logIn(request.email(), request.password(), clientIp);
	}

	@PostMapping("/refresh")
	AccessToken refresh(@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
		return this.sessions.refresh(sessionToken(authorization));
	}

	/** Succeeds even if the session is already gone, so logging out twice is harmless. */
	@DeleteMapping("/current")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logOut(@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
		this.sessions.logOut(sessionToken(authorization));
	}

	private static String sessionToken(String authorization) {
		if (authorization == null || !authorization.startsWith(BEARER)) {
			throw Problems.exception(HttpStatus.UNAUTHORIZED, "unauthenticated", "Authentication required");
		}
		return authorization.substring(BEARER.length());
	}

}
